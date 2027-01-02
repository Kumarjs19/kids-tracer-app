package com.example.kidstracer.features.accounts

import java.io.File
import java.io.FileOutputStream

/** What became of deleting a child. Only [DONE] means that nothing is left. */
enum class Removal { DONE, NO_CHILD,
    /** The phone could not even note the wish. Nothing was changed. */
    FAILED,
    /** The phone could not save it. Nothing of the child is gone yet, and the app tries again. */
    WAITING,
    /** The records are gone from the app, but the phone has not confirmed it or a photo is left. The app tries again. */
    UNFINISHED }

/** A child that is to be deleted. [last]: there was no other child. */
data class RemovalJob(val id: String, val name: String, val last: Boolean)

/**
 * The children that a grown-up has deleted and the phone has not finished with. Each is an empty file, because a full phone can often
 * still make one of those when it has no room for anything else. What is needed to finish stands in its name.
 */
class Removals(private val folder: File) {
    fun all(): List<RemovalJob> = folder.listFiles().orEmpty().sortedBy { it.name }.mapNotNull(::read)
    fun of(id: String): RemovalJob? = all().firstOrNull { it.id == id }

    /** False when the phone has no room for the note. */
    fun add(job: RemovalJob): Boolean {
        val f = File(folder, "${hex(job.id)}.${if (job.last) 1 else 0}.${hex(job.name.take(NAME))}")
        val made = f.isFile || runCatching { folder.mkdirs(); FileOutputStream(f).use { it.fd.sync() } }.isSuccess
        if (made) files(job.id).filter { it != f }.forEach { it.delete() } else f.delete()
        return made
    }

    fun end(id: String) { files(id).forEach { it.delete() } }

    private fun files(id: String) = folder.listFiles().orEmpty().filter { read(it)?.id == id }
    private fun read(f: File): RemovalJob? = runCatching { f.name.split('.').let { (id, last, name) -> RemovalJob(text(id), text(name), last == "1") } }.getOrNull()
    private fun hex(s: String) = s.toByteArray().joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
    private fun text(h: String) = h.chunked(2).map { it.toInt(16).toByte() }.toByteArray().toString(Charsets.UTF_8)

    private companion object { /** As long as a name can be. */ const val NAME = 24 }
}

/** What the grown-up reads when deleting did not work. */
object RemovalWords {
    fun title(r: Removal, name: String) = when (r) {
        Removal.WAITING -> "$name is not deleted yet"
        Removal.UNFINISHED -> "Deleting $name is not finished"
        else -> "$name was not deleted"
    }
    fun text(r: Removal, name: String): String? = when (r) {
        Removal.DONE, Removal.NO_CHILD -> null
        Removal.WAITING -> "The phone could not save this. Its storage may be full. All of $name's records and photos are still on this phone. " +
            "Please free some space. The app tries again each time it starts, or when you tap “Try again”."
        Removal.FAILED -> "The phone could not save this. Its storage may be full. Nothing was changed: all of $name's records and photos are still on this phone. " +
            "Please free some space and delete $name again."
        Removal.UNFINISHED -> "The phone could not finish this. Its storage may be full. Some of $name's data, such as photos, may still be on this phone. " +
            "Please free some space. The app tries again each time it starts, or when you tap “Try again”."
    }
    const val HISTORY = "The phone could not save this. Its storage may be full. Nothing was deleted. Please free some space and try again."
}
