package com.example.kidstracer.features.backup

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupFileEdgeCasesTest {
    private val folder = java.nio.file.Files.createTempDirectory("backup-edge").toFile()

    @After fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun zip(data: String, parts: String? = null): File {
        val file = File(folder, "backup.zip")
        val dataBytes = data.toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(dataBytes)
            .joinToString("") { "%02x".format(it) }
        ZipOutputStream(file.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("data.json"))
            out.write(dataBytes)
            out.closeEntry()
            out.putNextEntry(ZipEntry("parts.json"))
            out.write((parts ?: JSONObject().put("data.json", digest).toString()).toByteArray())
            out.closeEntry()
        }
        return file
    }

    private fun data(app: String = "Kids Tracer", version: Int = 1) = JSONObject()
        .put("app", app)
        .put("version", version)
        .put("made", 0L)
        .put("texts", JSONObject().put("child_name", "ರವಿ"))
        .put("ints", JSONObject())
        .put("longs", JSONObject())
        .toString()

    @Test fun distinguishesAnEmptyFileFromUnknownBytes() {
        val empty = File(folder, "empty.zip").apply { writeBytes(byteArrayOf()) }
        val unknown = File(folder, "unknown.zip").apply { writeText("not a zip") }

        assertTrue((BackupFile.check(empty) as BackupCheck.Bad).why.contains("damaged"))
        assertTrue((BackupFile.check(unknown) as BackupCheck.Bad).why.contains("not a Kids Tracer backup"))
    }

    @Test fun acceptsAnOlderVersionAndKeepsKannadaText() {
        val result = BackupFile.check(zip(data(version = 0))) as BackupCheck.Good

        assertEquals(0L, result.content.madeMs)
        assertEquals("ರವಿ", result.content.values["child_name"])
    }

    @Test fun refusesAFileFromANewerAppVersion() {
        val result = BackupFile.check(zip(data(version = 2))) as BackupCheck.Bad

        assertTrue(result.why.contains("newer version"))
    }

    @Test fun refusesAValidZipMadeByAnUnknownApp() {
        val result = BackupFile.check(zip(data(app = "Another app"))) as BackupCheck.Bad

        assertTrue(result.why.contains("not a Kids Tracer backup"))
    }

    @Test fun refusesAnArchiveWithAnUnlistedPart() {
        val result = BackupFile.check(zip(data(), """{"data.json":"wrong","notes.txt":"unlisted"}""")) as BackupCheck.Bad

        assertTrue(result.why.contains("damaged"))
    }
}
