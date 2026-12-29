package com.example.kidstracer.features.backup

import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** What a backup holds. [values] are the saved values of the children, [sheets] the worksheets that a grown-up made and named. */
data class BackupContent(val madeMs: Long, val values: Map<String, Any>, val sheets: String?)

/** One photo of a finished project. */
class BackupPhoto(val child: String, val name: String, val open: () -> InputStream)

sealed class BackupCheck {
    class Good(val content: BackupContent, val photos: List<BackupPhoto>) : BackupCheck()
    /** [why] is a sentence for the grown-up. */
    class Bad(val why: String) : BackupCheck()
}

/**
 * The backup file: a zip with the values, the photos and, as the last thing, a list of every part with its checksum.
 * A file that was cut short or changed has no list, or one that does not fit, and is refused as a whole.
 */
object BackupFile {
    private const val VERSION = 1
    private const val DATA = "data.json"
    private const val LIST = "parts.json"
    private val PHOTO = Regex("photos/([A-Za-z0-9_-]{1,64})/([A-Za-z0-9_-]{1,64})\\.jpg")
    /** Far more than the app can save, and little enough for any phone. */
    private const val MOST_DATA = 64L * 1024 * 1024
    private const val MOST_PHOTO = 32L * 1024 * 1024

    private const val DAMAGED = "This backup is damaged or was not saved to the end. Nothing was changed. Please try another one."
    private const val STRANGE = "This is not a Kids Tracer backup. Nothing was changed."

    /** Things that belong to this phone or its grown-up and never to a child: the PIN, limits, permissions and addresses. */
    private val STAYS = listOf("parent_pin", "teacher_pin", "math_", "install_id", "server_url", "voice_", "speech_", KeptStore.MARK)
    fun travels(key: String) = STAYS.none { key.startsWith(it) }

    fun write(out: OutputStream, content: BackupContent, photos: List<BackupPhoto>) {
        val parts = JSONObject()
        val zip = ZipOutputStream(out)
        fun part(name: String, from: InputStream) {
            zip.putNextEntry(ZipEntry(name))
            parts.put(name, from.use { copy(it, zip, Long.MAX_VALUE) })
            zip.closeEntry()
        }
        val o = JSONObject().put("app", "Kids Tracer").put("version", VERSION).put("made", content.madeMs)
        val texts = JSONObject(); val ints = JSONObject(); val longs = JSONObject()
        content.values.filterKeys(::travels).forEach { (k, v) -> when (v) { is String -> texts.put(k, v); is Int -> ints.put(k, v); is Long -> longs.put(k, v) } }
        o.put("texts", texts).put("ints", ints).put("longs", longs)
        content.sheets?.let { o.put("sheets", it) }
        part(DATA, o.toString().byteInputStream())
        photos.forEach { p -> part("photos/${p.child}/${p.name}.jpg", p.open()) }
        zip.putNextEntry(ZipEntry(LIST)); zip.write(parts.toString().toByteArray()); zip.closeEntry()
        zip.finish(); zip.flush()
    }

    /** Reads all of [file] and compares every part with the list. The photos can be opened as long as the file is there. */
    fun check(file: File): BackupCheck {
        val magic = ByteArray(2)
        val zipped = runCatching { file.inputStream().use { it.read(magic) == 2 } }.getOrDefault(false) && magic[0] == 'P'.code.toByte() && magic[1] == 'K'.code.toByte()
        if (!zipped) return BackupCheck.Bad(if (file.length() == 0L) DAMAGED else STRANGE)
        return try {
            ZipFile(file).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                if (DATA !in names) return BackupCheck.Bad(STRANGE)
                if (LIST !in names) return BackupCheck.Bad(DAMAGED)
                val list = JSONObject(text(zip, LIST))
                val listed = list.keys().asSequence().toSet()
                if (listed != names.toSet() - LIST || names.size != listed.size + 1 || listed.any { it != DATA && !PHOTO.matches(it) }) return BackupCheck.Bad(DAMAGED)
                listed.forEach { n -> if (zip.getInputStream(zip.getEntry(n)).use { copy(it, null, if (n == DATA) MOST_DATA else MOST_PHOTO) } != list.getString(n)) return BackupCheck.Bad(DAMAGED) }
                val o = JSONObject(text(zip, DATA))
                if (o.optString("app") != "Kids Tracer") return BackupCheck.Bad(STRANGE)
                if (o.getInt("version") > VERSION) return BackupCheck.Bad("This backup comes from a newer version of Kids Tracer. Please update the app first. Nothing was changed.")
                val values = HashMap<String, Any>()
                o.getJSONObject("texts").let { t -> t.keys().forEach { values[it] = t.getString(it) } }
                o.getJSONObject("ints").let { t -> t.keys().forEach { values[it] = t.getInt(it) } }
                o.getJSONObject("longs").let { t -> t.keys().forEach { values[it] = t.getLong(it) } }
                val photos = listed.mapNotNull { n -> PHOTO.matchEntire(n)?.let { m -> BackupPhoto(m.groupValues[1], m.groupValues[2]) { inside(file, n) } } }
                BackupCheck.Good(BackupContent(o.getLong("made"), values.filterKeys(::travels), o.optString("sheets", "").ifEmpty { null }), photos)
            }
        } catch (e: Exception) {
            BackupCheck.Bad(DAMAGED)
        }
    }

    /** One photo. Closing it closes the file too. */
    private fun inside(file: File, name: String): InputStream {
        val zip = ZipFile(file)
        return object : java.io.FilterInputStream(zip.getInputStream(zip.getEntry(name))) {
            override fun close() { super.close(); zip.close() }
        }
    }

    private fun text(zip: ZipFile, name: String): String = java.io.ByteArrayOutputStream().also { out -> zip.getInputStream(zip.getEntry(name)).use { copy(it, out, MOST_DATA) } }.toString("UTF-8")

    /** Copies and gives the checksum. */
    private fun copy(from: InputStream, to: OutputStream?, most: Long): String {
        val sum = MessageDigest.getInstance("SHA-256"); val buffer = ByteArray(64 * 1024); var size = 0L
        while (true) {
            val n = from.read(buffer); if (n < 0) break
            size += n; require(size <= most) { "too large" }
            sum.update(buffer, 0, n); to?.write(buffer, 0, n)
        }
        return sum.digest().joinToString("") { "%02x".format(it) }
    }
}
