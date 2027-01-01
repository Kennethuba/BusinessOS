package com.example.businessos.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupArchiveTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun lockedFileNeedsItsPasswordAndBringsPicturesBack() {
        val files = temp.newFolder("files")
        File(files, "logos").mkdirs()
        File(files, "logos/a.png").writeText("picture")
        val db = temp.newFile("live.db").apply { writeText("records") }

        val locked = BackupArchive.pack(db, files, "secret1")
        assertTrue(BackupArchive.isLocked(locked))
        assertFalse(String(locked).contains("records"))
        assertNull(BackupArchive.unlock(locked, "secret2"))

        val out = temp.newFolder("out")
        BackupArchive.unpack(BackupArchive.unlock(locked, "secret1")!!, out)
        assertEquals("records", File(out, BackupArchive.DATABASE).readText())
        assertEquals("picture", File(out, "logos/a.png").readText())

        assertTrue(BackupArchive.isZip(BackupArchive.pack(db, files, "")))
    }

    @Test
    fun aCraftedFileCannotWriteOutsideItsFolder() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { z ->
            for (name in listOf("../escape", "logos/../../escape", "other/x")) {
                z.putNextEntry(ZipEntry(name)); z.write(1); z.closeEntry()
            }
        }
        val out = temp.newFolder("root", "out")
        BackupArchive.unpack(bytes.toByteArray(), out)
        assertTrue(out.list().isNullOrEmpty())
        assertFalse(File(out.parentFile, "escape").exists())
    }
}
