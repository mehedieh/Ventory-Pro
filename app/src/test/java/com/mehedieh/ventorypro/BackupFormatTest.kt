package com.mehedieh.ventorypro

import com.mehedieh.ventorypro.backup.BackupException
import com.mehedieh.ventorypro.backup.BackupFormat
import com.mehedieh.ventorypro.backup.BackupManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupFormatTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun manifest(schema: Int = 1) = BackupManifest(dbSchemaVersion = schema, appVersionName = "1.0.0", appVersionCode = 1,
        createdAt = 1, device = "test", files = emptyList())

    private fun makeBackup(schema: Int = 1): ByteArray {
        val db = tmp.newFile("ventory.db").apply { writeBytes(ByteArray(4096) { (it % 251).toByte() }) }
        val img = tmp.newFile("a.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val settings = tmp.newFile("settings.json").apply { writeText("{}") }
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, manifest(schema), mapOf(BackupFormat.DB to db, BackupFormat.IMAGES + "a.jpg" to img, BackupFormat.SETTINGS to settings))
        return out.toByteArray()
    }

    private fun extract(bytes: ByteArray): File = tmp.newFolder().also { BackupFormat.extract(bytes.inputStream(), it) }

    @Test fun roundTripVerifies() {
        val dir = extract(makeBackup())
        val m = BackupFormat.verify(dir, maxSchemaVersion = 1)
        assertEquals(3, m.files.size)
        assertTrue(m.files.all { it.sha256.length == 64 })
    }

    @Test fun manifestIsFirstEntry() {
        ZipInputStream(makeBackup().inputStream()).use { assertEquals(BackupFormat.MANIFEST, it.nextEntry!!.name) }
    }

    @Test fun corruptedFileIsRejected() {
        val dir = extract(makeBackup())
        File(dir, BackupFormat.DB).apply { writeBytes(readBytes().also { it[100] = (it[100] + 1).toByte() }) }
        expectFailure("checksum") { BackupFormat.verify(dir, 1) }
    }

    @Test fun missingFileIsRejected() {
        val dir = extract(makeBackup())
        File(dir, "images/a.jpg").delete()
        expectFailure("incomplete") { BackupFormat.verify(dir, 1) }
    }

    @Test fun unexpectedFileIsRejected() {
        val dir = extract(makeBackup())
        File(dir, "evil.sh").writeText("x")
        expectFailure("unexpected") { BackupFormat.verify(dir, 1) }
    }

    @Test fun newerSchemaIsRejected() {
        expectFailure("newer") { BackupFormat.verify(extract(makeBackup(schema = 99)), 1) }
    }

    @Test fun notABackupIsRejected() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { it.putNextEntry(ZipEntry("hello.txt")); it.write("hi".toByteArray()); it.closeEntry() }
        expectFailure("manifest") { BackupFormat.verify(extract(out.toByteArray()), 1) }
    }

    @Test fun zipSlipIsBlocked() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { it.putNextEntry(ZipEntry("../../outside.txt")); it.write("x".toByteArray()); it.closeEntry() }
        expectFailure("unsafe") { BackupFormat.extract(out.toByteArray().inputStream(), tmp.newFolder()) }
    }

    private fun expectFailure(fragment: String, block: () -> Unit) {
        try { block(); fail("Expected BackupException containing '$fragment'") } catch (e: BackupException) {
            assertTrue("'${e.message}' should contain '$fragment'", e.message!!.contains(fragment, ignoreCase = true))
        }
    }
}
