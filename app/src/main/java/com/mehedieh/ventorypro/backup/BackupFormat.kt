package com.mehedieh.ventorypro.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupFile(val path: String, val size: Long, val sha256: String)

@Serializable
data class BackupManifest(
    val format: String = FORMAT,
    val formatVersion: Int = FORMAT_VERSION,
    val dbSchemaVersion: Int,
    val appVersionName: String,
    val appVersionCode: Int,
    val createdAt: Long,
    val device: String,
    val counts: Map<String, Long> = emptyMap(),
    val files: List<BackupFile>,
) {
    companion object {
        const val FORMAT = "ventory-pro-backup"
        const val FORMAT_VERSION = 1
    }
}

class BackupException(message: String) : Exception(message)

/** Pure (JVM-testable) ZIP packing / unpacking / verification. */
object BackupFormat {
    const val MANIFEST = "manifest.json"
    const val DB = "database/ventory.db"
    const val SETTINGS = "settings.json"
    const val LICENSE = "license.txt"
    const val IMAGES = "images/"
    private const val MAX_ENTRIES = 20_000
    private const val MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024

    val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    fun sha256(file: File): String = file.inputStream().use { sha256(it) }

    fun sha256(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** [files] maps archive path -> source file. Manifest is written first. */
    fun write(out: OutputStream, manifestBase: BackupManifest, files: Map<String, File>): BackupManifest {
        val entries = files.map { (path, f) -> BackupFile(path, f.length(), sha256(f)) }.sortedBy { it.path }
        val manifest = manifestBase.copy(files = entries)
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(json.encodeToString(BackupManifest.serializer(), manifest).toByteArray())
            zip.closeEntry()
            entries.forEach { e ->
                zip.putNextEntry(ZipEntry(e.path))
                files.getValue(e.path).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return manifest
    }

    /** Extract into [dest] (must be empty) with zip-slip and size guards. */
    fun extract(input: InputStream, dest: File) {
        dest.mkdirs()
        val root = dest.canonicalFile
        var count = 0
        var total = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++count > MAX_ENTRIES) throw BackupException("Backup contains too many files")
                val target = File(root, entry.name).canonicalFile
                if (!target.path.startsWith(root.path + File.separator)) throw BackupException("Backup contains an unsafe path")
                if (entry.isDirectory) { target.mkdirs(); continue }
                target.parentFile?.mkdirs()
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = zip.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_TOTAL_BYTES) throw BackupException("Backup is too large")
                        out.write(buf, 0, n)
                    }
                }
            }
        }
    }

    /** Validate an extracted backup directory against its manifest. */
    fun verify(dir: File, maxSchemaVersion: Int): BackupManifest {
        val mf = File(dir, MANIFEST)
        if (!mf.exists()) throw BackupException("Not a Ventory Pro backup (manifest missing)")
        val manifest = runCatching { json.decodeFromString(BackupManifest.serializer(), mf.readText()) }
            .getOrElse { throw BackupException("Backup manifest is unreadable") }
        if (manifest.format != BackupManifest.FORMAT) throw BackupException("Not a Ventory Pro backup")
        if (manifest.formatVersion > BackupManifest.FORMAT_VERSION) throw BackupException("Backup was made by a newer version of Ventory Pro. Update the app first.")
        if (manifest.dbSchemaVersion > maxSchemaVersion) throw BackupException("Backup database is newer than this app supports. Update the app first.")
        if (manifest.files.none { it.path == DB }) throw BackupException("Backup has no database")
        val listed = manifest.files.map { it.path }.toSet()
        manifest.files.forEach { e ->
            val f = File(dir, e.path)
            if (!f.exists()) throw BackupException("Backup is incomplete (${e.path} missing)")
            if (f.length() != e.size || sha256(f) != e.sha256) throw BackupException("Backup is corrupted (${e.path} checksum mismatch)")
        }
        dir.walkTopDown().filter { it.isFile }.forEach { f ->
            val rel = f.relativeTo(dir).invariantSeparatorsPath
            if (rel != MANIFEST && rel !in listed) throw BackupException("Backup contains unexpected file $rel")
        }
        return manifest
    }
}
