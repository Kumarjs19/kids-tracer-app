package com.example.kidstracer.features.backup

import java.io.File

/** What became of a piece of saved data that could not be read. */
enum class Repair {
    /** The second copy was whole and took its place. Nothing is lost. */
    COPY,
    /** There was no whole copy. Every entry that could still be read was kept. */
    PART,
    /** Nothing could be read, and there was no copy. */
    LOST,
}

/** One unreadable piece of data that was put aside. [key] is the name it was saved under. */
data class SetAsideNote(val file: File, val atMs: Long, val key: String, val repair: Repair, val seen: Boolean)

/**
 * The unreadable text itself, one file each, so that nothing is thrown away and somebody can still look at it.
 * What happened is written in the name of the file: time, repair, whether a grown-up has seen the message, and the key.
 */
class SetAside(private val folder: File) {
    fun keep(key: String, raw: String, repair: Repair, atMs: Long): Boolean = runCatching {
        folder.mkdirs()
        val name = "$atMs.$repair.new.${key.replace(Regex("[^A-Za-z0-9_-]"), "_")}"
        // Written under another name first, so that a half-written file never counts.
        val part = File(folder, "$name.part")
        part.writeText(raw)
        check(part.renameTo(File(folder, "$name.txt")))
        // Messages that a grown-up has seen make room first.
        val all = notes()
        (all.filter { it.seen }.sortedBy { it.atMs } + all.filter { !it.seen }.sortedBy { it.atMs }).take((all.size - MOST).coerceAtLeast(0)).forEach { it.file.delete() }
        true
    }.getOrDefault(false)

    /** Newest first. */
    fun notes(): List<SetAsideNote> = folder.listFiles().orEmpty().mapNotNull { f ->
        val p = f.name.removeSuffix(".txt").split('.', limit = 4)
        if (!f.name.endsWith(".txt") || p.size < 4) return@mapNotNull null
        SetAsideNote(f, p[0].toLongOrNull() ?: return@mapNotNull null, p[3], runCatching { Repair.valueOf(p[1]) }.getOrNull() ?: return@mapNotNull null, p[2] == "seen")
    }.sortedByDescending { it.atMs }

    fun unseen(): List<SetAsideNote> = notes().filter { !it.seen }

    /** The message is not shown again. The text stays. */
    fun saw(n: SetAsideNote) { n.file.renameTo(File(n.file.parentFile, n.file.name.replaceFirst(".new.", ".seen."))) }

    /** A deleted child must not live on in here: every text that has one of [words] in it is deleted as a whole. */
    fun forget(words: List<String>) {
        val w = words.filter { it.isNotBlank() }
        folder.listFiles().orEmpty().filter { f -> w.any { it in f.name } || runCatching { f.readText() }.getOrDefault("").let { t -> w.any { it in t } } }.forEach { it.delete() }
    }

    fun forgetAll() { folder.deleteRecursively() }

    companion object { const val MOST = 20 }
}
