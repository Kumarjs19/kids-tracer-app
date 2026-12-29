package com.example.kidstracer.features.backup

import android.content.Context
import android.net.Uri
import com.example.kidstracer.features.learning.CraftPhotos
import com.example.kidstracer.features.learning.craftPhotos
import com.example.kidstracer.features.progress.ProgressRepository
import java.io.File

/** Saves and restores backup files. Everything here reads and writes files, so it must not run on the screen's thread. */
class Backups(private val context: Context) {
    private val store = keptStore(context)
    private val photos: CraftPhotos = craftPhotos(context)
    private val sheets = context.getSharedPreferences("worksheet_assignments", Context.MODE_PRIVATE)
    private val folder = File(context.cacheDir, "backup")

    /** Writes the backup to [to], which the grown-up chose, and reads it again. Gives a sentence for the grown-up. */
    fun save(to: Uri): String {
        val made = File(folder.apply { mkdirs() }, "made.zip"); val back = File(folder, "read.zip")
        try {
            // Makes sure that the list of children is there and whole.
            val children = ProgressRepository(store).students()
            val pictures = children.flatMap { s -> folderOf(s.id).listFiles().orEmpty().filter { it.extension == "jpg" }.map { f -> BackupPhoto(f.parentFile!!.name, f.nameWithoutExtension) { f.inputStream() } } }
            made.outputStream().use { BackupFile.write(it, BackupContent(System.currentTimeMillis(), store.all(), sheets.getString(SHEETS, null)), pictures) }
            if (BackupFile.check(made) !is BackupCheck.Good) return NOT_SAVED
            val out = runCatching { context.contentResolver.openOutputStream(to, "wt") }.getOrNull() ?: context.contentResolver.openOutputStream(to) ?: return NOT_SAVED
            out.use { o -> made.inputStream().use { it.copyTo(o) } }
            val same = runCatching { fetch(to, back); back.length() == made.length() && BackupFile.check(back) is BackupCheck.Good }.getOrNull()
            return when (same) {
                true -> "The backup is saved, and the app has read it again to make sure. It holds ${names(children.map { it.name })}."
                false -> NOT_SAVED
                null -> "The backup was sent to the place you chose, but the app could not read it again there. Please check that the file is there."
            }
        } catch (e: Exception) {
            return NOT_SAVED
        } finally { made.delete(); back.delete() }
    }

    class Opened(val file: File, val content: BackupContent, val photos: List<BackupPhoto>, val plan: RestorePlan)

    /** Reads a backup and works out what restoring it would do. Nothing is changed. The failure's message is for the grown-up. */
    fun open(from: Uri): Result<Opened> = runCatching {
        val file = File(folder.apply { mkdirs() }, "chosen.zip")
        runCatching { fetch(from, file) }.getOrElse { throw Refused("This file could not be opened. Nothing was changed.") }
        when (val c = BackupFile.check(file)) {
            is BackupCheck.Bad -> throw Refused(c.why)
            is BackupCheck.Good -> {
                val plan = plan(c.content) ?: throw Refused("There are no children in this backup. Nothing was changed.")
                Restore.problem(plan)?.let { throw Refused(it) }
                Opened(file, c.content, c.photos, plan)
            }
        }
    }.recoverCatching { throw if (it is Refused) it else Refused("This backup could not be read. Nothing was changed.") }

    class Refused(message: String) : Exception(message)

    private fun plan(c: BackupContent) = Restore.plan(store.all(), sheets.getString(SHEETS, null), c)

    /** The same backup, compared with what the phone holds now: a child may have practised since the question was asked. */
    fun again(o: Opened) = Opened(o.file, o.content, o.photos, plan(o.content) ?: o.plan)

    /** Does what the grown-up has read and agreed to. */
    fun restore(o: Opened): String {
        val ready = File(folder, "photos")
        try {
            // The photos come out first: when there is no room for them, nothing has been changed yet.
            ready.deleteRecursively()
            val kept = o.photos.filter { it.child in o.plan.children }
            runCatching { kept.forEach { p -> File(ready, "${p.child}/${p.name}.jpg").also { it.parentFile!!.mkdirs() }.outputStream().use { out -> p.open().use { it.copyTo(out) } } } }
                .onFailure { return "There is not enough room on this phone for the photos in this backup. Nothing was changed." }
            if (!store.change(o.plan.changes, wait = true)) return "The phone could not save the restored data. Is there room left on it? Please try again."
            o.plan.sheets?.let { sheets.edit().putString(SHEETS, it).commit() }
            var missing = 0
            (o.plan.children + listOfNotNull(o.plan.starter)).forEach { photos.forget(it) }
            kept.forEach { p -> val to = photos.file(p.child, p.name); runCatching { File(ready, "${p.child}/${p.name}.jpg").copyTo(to, overwrite = true) }.onFailure { missing++ } }
            return "Restored: ${names(ProgressRepository(store).students().filter { it.id in o.plan.children }.map { it.name })}." + if (missing > 0) " $missing photos could not be saved." else ""
        } finally { ready.deleteRecursively(); close() }
    }

    /** Removes the copy of the chosen backup from this phone's cache. */
    fun close() { folder.deleteRecursively() }

    private fun folderOf(child: String) = photos.file(child, "x").parentFile!!
    private fun fetch(from: Uri, to: File) { (context.contentResolver.openInputStream(from) ?: error("no file")).use { i ->
        to.outputStream().use { o ->
            // Whatever was picked by mistake, a film for example, must not fill up the phone.
            val buffer = ByteArray(64 * 1024); var size = 0L
            while (true) { val n = i.read(buffer); if (n < 0) break; size += n; check(size <= MOST) { "too large" }; o.write(buffer, 0, n) }
        }
    } }

    companion object {
        private const val MOST = 300L * 1024 * 1024
        private const val SHEETS = "assignments_v1"
        const val NOT_SAVED = "The backup could not be saved. Is there room left in the place you chose? Please try again."
        fun names(all: List<String>) = if (all.size <= 1) all.joinToString() else all.dropLast(1).joinToString(", ") + " and " + all.last()
    }
}
