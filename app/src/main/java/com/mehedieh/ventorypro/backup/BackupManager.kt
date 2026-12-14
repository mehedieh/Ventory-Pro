package com.mehedieh.ventorypro.backup

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import com.mehedieh.ventorypro.BuildConfig
import com.mehedieh.ventorypro.MainActivity
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.licensing.LicenseManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

data class ValidatedBackup(val dir: File, val manifest: BackupManifest)

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: VentoryDatabase,
    private val settings: SettingsRepository,
    private val license: LicenseManager,
) {
    private val mutex = Mutex()
    private val imagesDir get() = File(context.filesDir, "images")
    private val stagingDir get() = File(context.cacheDir, "restore_staging")
    private val safetyDir get() = File(context.filesDir, "safety_backups")

    fun suggestedName(prefix: String = "VentoryPro-backup"): String =
        "$prefix-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.zip"

    /** Create a complete backup ZIP at [target]. */
    suspend fun createBackup(target: File): BackupManifest = mutex.withLock { createBackupLocked(target) }

    private suspend fun createBackupLocked(target: File): BackupManifest =
        withContext(Dispatchers.IO) {
            val work = File(context.cacheDir, "backup_work").apply { deleteRecursively(); mkdirs() }
            try {
                val dbCopy = snapshotDatabase(work)
                val files = linkedMapOf<String, File>(BackupFormat.DB to dbCopy)
                File(work, "settings.json").apply { writeText(settings.exportJson()) }.also { files[BackupFormat.SETTINGS] = it }
                license.currentToken()?.let { t -> File(work, "license.txt").apply { writeText(t) }.also { files[BackupFormat.LICENSE] = it } }
                imagesDir.listFiles()?.filter { it.isFile }?.forEach { files[BackupFormat.IMAGES + it.name] = it }
                val counts = countRows(dbCopy)
                val base = BackupManifest(
                    dbSchemaVersion = VentoryDatabase.VERSION, appVersionName = BuildConfig.VERSION_NAME,
                    appVersionCode = BuildConfig.VERSION_CODE, createdAt = System.currentTimeMillis(),
                    device = "${Build.MANUFACTURER} ${Build.MODEL}", counts = counts, files = emptyList(),
                )
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, target.name + ".part")
                val manifest = tmp.outputStream().use { BackupFormat.write(it, base, files) }
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) throw BackupException("Could not finalise backup file")
                manifest
            } finally {
                work.deleteRecursively()
            }
        }

    /** Write a backup to a user-chosen document (Storage Access Framework). */
    suspend fun createBackupTo(uri: Uri): BackupManifest {
        val tmp = File(context.cacheDir, "exports/" + suggestedName())
        val m = createBackup(tmp)
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri, "w")?.use { out -> tmp.inputStream().use { it.copyTo(out) } }
                ?: throw BackupException("Could not open the selected location")
            tmp.delete()
        }
        settings.update { it.copy(lastLocalBackupAt = System.currentTimeMillis()) }
        return m
    }

    /**
     * Copy the live DB consistently: copy db + WAL while holding a write transaction (no writer can
     * interleave), then fold the WAL into a standalone file and run an integrity check.
     */
    private fun snapshotDatabase(work: File): File {
        val live = context.getDatabasePath(VentoryDatabase.NAME)
        val out = File(work, "ventory.db")
        val wal = File(live.path + "-wal")
        val sdb = db.openHelper.writableDatabase
        runCatching { sdb.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() } }
        sdb.beginTransaction()
        try {
            live.copyTo(out, overwrite = true)
            if (wal.exists()) wal.copyTo(File(out.path + "-wal"), overwrite = true)
        } finally {
            sdb.endTransaction()
        }
        SQLiteDatabase.openDatabase(out.path, null, SQLiteDatabase.OPEN_READWRITE).use { c ->
            c.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            c.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
            checkIntegrity(c)
        }
        File(out.path + "-wal").delete(); File(out.path + "-shm").delete()
        return out
    }

    private fun checkIntegrity(c: SQLiteDatabase) {
        c.rawQuery("PRAGMA integrity_check", null).use {
            if (!it.moveToFirst() || it.getString(0) != "ok") throw BackupException("Database integrity check failed")
        }
    }

    private fun countRows(dbFile: File): Map<String, Long> =
        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { c ->
            listOf("products", "sales", "purchases", "customers", "suppliers", "expenses", "stock_movements").associateWith { t ->
                runCatching { c.rawQuery("SELECT COUNT(*) FROM $t", null).use { it.moveToFirst(); it.getLong(0) } }.getOrDefault(0)
            }
        }

    /** Extract + fully validate a backup. Nothing in the live data is touched. */
    suspend fun validate(uri: Uri): ValidatedBackup = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw BackupException("Could not open the backup file")
        input.use { validateStream(it) }
    }

    suspend fun validate(file: File): ValidatedBackup = withContext(Dispatchers.IO) { file.inputStream().use { validateStream(it) } }

    private fun validateStream(input: java.io.InputStream): ValidatedBackup {
        val dir = stagingDir.apply { deleteRecursively(); mkdirs() }
        try {
            BackupFormat.extract(input, dir)
            val manifest = BackupFormat.verify(dir, VentoryDatabase.VERSION)
            val dbFile = File(dir, BackupFormat.DB)
            SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { c ->
                checkIntegrity(c)
                c.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('products','sales','stock_movements')", null)
                    .use { if (it.count < 3) throw BackupException("Backup database is missing required tables") }
            }
            return ValidatedBackup(dir, manifest)
        } catch (e: BackupException) {
            dir.deleteRecursively(); throw e
        } catch (e: Exception) {
            dir.deleteRecursively(); throw BackupException("Backup file is damaged or not a ZIP archive")
        }
    }

    /**
     * Replace all local data with [backup]. Optionally writes a safety backup of the current data first.
     * The swap is journalled so an interrupted restore is rolled back (or completed) on next launch.
     * The process restarts afterwards.
     */
    suspend fun applyRestore(backup: ValidatedBackup, safetyBackup: Boolean): File? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val safety = if (safetyBackup) {
                safetyDir.mkdirs()
                val f = File(safetyDir, suggestedName("safety"))
                createBackupLocked(f)
                safetyDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }
                f
            } else null
            db.close()
            RestoreJournal(context).swap(backup.dir)
            File(backup.dir, BackupFormat.SETTINGS).takeIf { it.exists() }?.let { settings.importJson(it.readText()) }
            File(backup.dir, BackupFormat.LICENSE).takeIf { it.exists() }?.let { license.restoreFromBackup(it.readText().trim()) }
            RestoreJournal(context).finish()
            backup.dir.deleteRecursively()
            safety
        }
    }

    fun safetyBackups(): List<File> = safetyDir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()

    fun restartApp() {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }
}
