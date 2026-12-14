package com.mehedieh.ventorypro.backup

import android.content.Context
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import java.io.File

/**
 * Crash-safe data swap for restores.
 *
 * States written to `restore.journal`:
 *   SWAPPING  - old files are being moved aside / new files moved in. On recovery: roll back.
 *   COMMITTED - new files fully in place. On recovery: discard the old copy.
 * [recover] must run before Room opens the database (Application.onCreate).
 */
class RestoreJournal(private val context: Context) {
    private val journal = File(context.filesDir, "restore.journal")
    private val oldDir = File(context.filesDir, "restore_old")
    private val dbFile get() = context.getDatabasePath(VentoryDatabase.NAME)
    private val images = File(context.filesDir, "images")
    private val dbSidecars get() = listOf(dbFile, File(dbFile.path + "-wal"), File(dbFile.path + "-shm"), File(dbFile.path + "-journal"))

    fun swap(staging: File) {
        oldDir.deleteRecursively(); oldDir.mkdirs()
        write("SWAPPING")
        dbSidecars.forEach { f -> if (f.exists()) move(f, File(oldDir, "db/" + f.name)) }
        if (images.exists()) move(images, File(oldDir, "images"))
        dbFile.parentFile?.mkdirs()
        move(File(staging, BackupFormat.DB), dbFile)
        val stagedImages = File(staging, "images")
        if (stagedImages.exists()) move(stagedImages, images) else images.mkdirs()
        write("COMMITTED")
    }

    fun finish() {
        oldDir.deleteRecursively()
        journal.delete()
    }

    fun recover() {
        if (!journal.exists()) return
        when (journal.readText().trim()) {
            "COMMITTED" -> finish()
            else -> {
                // Roll back: remove anything partially moved in and restore the old files.
                File(oldDir, "db").listFiles()?.let { saved ->
                    dbSidecars.forEach { it.delete() }
                    saved.forEach { move(it, File(dbFile.parentFile, it.name)) }
                }
                File(oldDir, "images").takeIf { it.exists() }?.let { images.deleteRecursively(); move(it, images) }
                finish()
            }
        }
    }

    private fun write(state: String) {
        val tmp = File(journal.path + ".tmp")
        tmp.writeText(state)
        tmp.renameTo(journal)
    }

    private fun move(from: File, to: File) {
        to.parentFile?.mkdirs()
        if (to.exists()) to.deleteRecursively()
        if (!from.renameTo(to)) {
            if (from.isDirectory) from.copyRecursively(to, overwrite = true) else from.copyTo(to, overwrite = true)
            from.deleteRecursively()
        }
    }
}
