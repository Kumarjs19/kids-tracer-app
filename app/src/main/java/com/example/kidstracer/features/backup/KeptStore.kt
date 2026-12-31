package com.example.kidstracer.features.backup

import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.mathteacher.data.HeldChanges
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.features.worksheet.engine.AssignmentStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** A store that can be read and changed as a whole. */
interface WholeStore : KeyValueStore {
    fun all(): Map<String, Any>

    /** Writes everything in one go; null removes a key. With [wait] the answer says whether it is really on the phone. */
    fun change(changes: Map<String, Any?>, wait: Boolean = false): Boolean

    /** The text of the file behind this store, for when the phone could not read it. */
    fun raw(): String? = null
}

/**
 * Keeps a second copy of everything that is saved, and checks lists before they are used.
 *
 * The rest of the app reads a list that is broken as an empty one, and the next save would then write over it. So a value that cannot be
 * read never leaves this class: the text is put aside first, and then the second copy takes its place, or whatever can still be read.
 *
 * The copy is always written before the original. If the app stops in between, the copy is the newer of the two, never the older.
 */
class KeptStore(private val main: WholeStore, private val copy: WholeStore, val aside: SetAside, private val now: () -> Long = { System.currentTimeMillis() }) : KeyValueStore {
    /** The very text that was found whole, by key, so that each one is checked once and not at every read. */
    private val whole = ConcurrentHashMap<String, String>()

    init { open() }

    /** Once for each start of the app: puts back what one of the two files has lost. */
    private fun open() {
        val m = main.all(); val c = copy.all()
        val known = MARK in m; val copied = MARK in c
        if (!known && copied && m.isEmpty()) {
            // The phone could not read the file and starts with an empty one.
            aside.keep(FILE, main.raw().orEmpty(), Repair.COPY, now())
            main.change(c)
            return
        }
        if (!known && m.isEmpty()) main.raw()?.takeIf { "<string" in it }?.let { aside.keep(FILE, it, Repair.LOST, now()) }
        if (known && copied) {
            val back = c - m.keys; val missing = m - c.keys
            if (missing.isNotEmpty()) copy.change(missing)
            if (back.isNotEmpty()) main.change(back)
            return
        }
        copy.change((c.keys - m.keys).associateWith { null } + m + (MARK to 1))
        if (!known) main.change(mapOf(MARK to 1))
    }

    override fun getString(key: String): String? {
        val v = main.getString(key) ?: return null
        if (whole[key] === v) return v
        synchronized(this) {
            val again = main.getString(key) ?: return null
            if (whole[key] !== again && !readable(key, again)) return repair(key, again)
            whole[key] = again
            return again
        }
    }

    private fun readable(key: String, v: String): Boolean = when {
        key in ROWS -> rows(key, v) != null
        looksLikeJson(v) -> parses(v)
        // A number or a word is fine as it is, unless this place used to hold a list.
        else -> copy.getString(key)?.let { looksLikeJson(it) && parses(it) } != true
    }

    /** The rows of a list, or null when it is not a list or has a row that the app would skip. */
    private fun rows(key: String, v: String): List<JSONObject>? = runCatching {
        val a = JSONArray(v); val ok = ROWS.getValue(key)
        (0 until a.length()).map { a.getJSONObject(it) }.takeIf { all -> all.all(ok) }
    }.getOrNull()

    private fun repair(key: String, broken: String): String? {
        val second = copy.getString(key)?.takeIf { readable(key, it) && (key in ROWS || looksLikeJson(it)) }
        val saved = second ?: part(key, broken)
        aside.keep(key, broken, if (second != null) Repair.COPY else if (saved != null) Repair.PART else Repair.LOST, now())
        copy.change(mapOf(key to saved)); main.change(mapOf(key to saved))
        // The store may hand out another object with the same words from now on.
        return main.getString(key)?.also { whole[key] = it }
    }

    /** What can still be read of a list. */
    private fun part(key: String, broken: String): String? {
        if (!broken.trimStart().startsWith("[")) return if (key == ProgressRepository.K_STUDENTS) children(emptyList()) else null
        val left = JsonRows.readable(broken).filter { ROWS[key]?.invoke(it) ?: true }
        if (key == ProgressRepository.K_STUDENTS) return children(ProgressRepository.decodeStudents(JSONArray(left).toString()))
        return if (left.isEmpty()) null else JSONArray(left).toString()
    }

    /**
     * Children whose names are gone still have their work, saved under their id. They come back as "Child 1", "Child 2",
     * so that the work is not orphaned and a grown-up can type the names again.
     */
    private fun children(found: List<Student>): String? {
        val all = main.all()
        val ids = linkedSetOf<String>()
        (all[ProgressRepository.K_CURRENT] as? String)?.let { ids += it }
        (all[ProgressRepository.K_RECORDS] as? String)?.let { r -> JsonRows.readable(r).forEach { ids += it.optString("s") } }
        (all[ClassRepository.K_SUBS] as? String)?.let { r -> JsonRows.readable(r).forEach { ids += it.optString("s") } }
        // A child without any practice yet may still have work to do. Removing a child takes the id off every assignment, so nobody comes back by mistake.
        (all[ClassRepository.K_ASSIGN] as? String)?.let { r -> ClassRepository.decodeAssignments(JSONArray(JsonRows.readable(r)).toString()).forEach { ids += it.studentIds } }
        all.keys.forEach { k -> OWNER.find(k)?.let { ids += it.groupValues[1] } }
        val names = found.map { it.name.lowercase() }.toMutableSet()
        var n = 0
        val lost = (ids - found.map { it.id }.toSet()).filter { it.isNotBlank() }.take((ProgressRepository.MAX_STUDENTS - found.size).coerceAtLeast(0)).map { id ->
            do n++ while (!names.add("child $n"))
            Student(id, "Child $n")
        }
        return (found + lost).takeIf { it.isNotEmpty() }?.let(ProgressRepository::encodeStudents)
    }

    override fun putString(key: String, value: String) = synchronized(this) { copy.putString(key, value); main.putString(key, value); whole[key] = value }
    override fun getInt(key: String, default: Int) = main.getInt(key, default)
    override fun putInt(key: String, value: Int) { copy.putInt(key, value); main.putInt(key, value) }
    override fun getLong(key: String, default: Long) = main.getLong(key, default)
    override fun putLong(key: String, value: Long) { copy.putLong(key, value); main.putLong(key, value) }
    override fun remove(key: String) { copy.remove(key); main.remove(key) }

    override fun <T> together(block: (KeyValueStore) -> T): T {
        val held = HeldChanges(this)
        val result = block(held)
        if (held.changes.isNotEmpty()) change(held.changes)
        return result
    }

    fun change(changes: Map<String, Any?>, wait: Boolean = false): Boolean = synchronized(this) {
        copy.change(changes, wait)
        main.change(changes, wait)
    }

    /** Everything that is saved, with broken values already repaired. */
    fun all(): Map<String, Any> {
        main.all().forEach { (k, v) -> if (v is String) getString(k) }
        return main.all() - MARK
    }

    override fun forgetSetAside(words: List<String>?) = if (words == null) aside.forgetAll() else aside.forget(words)

    companion object {
        /** Says that a file has been in use, so that an empty one is known to be a lost one. */
        const val MARK = "kept_twice"
        /** The name under which a whole file is put aside. */
        const val FILE = "everything"
        /** The end of a key that belongs to one child: ids are eight letters and digits. */
        private val OWNER = Regex("_([0-9a-f]{8})$")

        /** The lists where one lost row is lost work, each with the check that the app itself makes when it reads a row. */
        private val ROWS: Map<String, (JSONObject) -> Boolean> = mapOf(
            ProgressRepository.K_STUDENTS to { o -> reads { ProgressRepository.student(o) } },
            ProgressRepository.K_RECORDS to { o -> reads { ProgressRepository.readRecord(o) } },
            ClassRepository.K_ASSIGN to { o -> reads { ClassRepository.assignment(o) } },
            ClassRepository.K_SUBS to { o -> reads { ClassRepository.submission(o) } },
            AssignmentStore.KEY to { o -> reads { AssignmentStore.spec(o) } },
        )

        private fun reads(read: () -> Any) = runCatching(read).isSuccess
        private fun looksLikeJson(v: String) = v.trimStart().firstOrNull().let { it == '[' || it == '{' }
        private fun parses(v: String) = runCatching { if (v.trimStart().startsWith("[")) JSONArray(v) else JSONObject(v) }.isSuccess
    }
}

/**
 * The second copy. Values with whole pages of writing in them go to files of their own, because Android writes the whole file
 * again for every change, also when it is only one answer in a lesson. [big] holds the start of such keys.
 */
class SplitStore(private val rest: WholeStore, private val big: Map<String, WholeStore>) : WholeStore {
    private fun at(key: String) = big.entries.firstOrNull { key.startsWith(it.key) }?.value ?: rest
    override fun getString(key: String) = at(key).getString(key)
    override fun putString(key: String, value: String) = at(key).putString(key, value)
    override fun getInt(key: String, default: Int) = at(key).getInt(key, default)
    override fun putInt(key: String, value: Int) = at(key).putInt(key, value)
    override fun getLong(key: String, default: Long) = at(key).getLong(key, default)
    override fun putLong(key: String, value: Long) = at(key).putLong(key, value)
    override fun remove(key: String) = at(key).remove(key)
    override fun all(): Map<String, Any> = big.values.toSet().fold(rest.all()) { m, s -> m + s.all() }
    override fun change(changes: Map<String, Any?>, wait: Boolean): Boolean =
        changes.entries.groupBy { at(it.key) }.map { (s, e) -> s.change(e.associate { it.key to it.value }, wait) }.all { it }
}

/** Reads the entries of a list one by one, so that a cut or broken one does not take the others with it. */
object JsonRows {
    fun readable(json: String): List<JSONObject> {
        val rows = mutableListOf<JSONObject>()
        var depth = 0; var start = -1; var inText = false; var i = 0
        while (i < json.length) {
            val c = json[i]
            if (inText) {
                if (c == '\\') i++ else if (c == '"') inText = false
            } else when (c) {
                '"' -> if (depth > 0) inText = true
                '{', '[' -> if (depth > 0) depth++ else if (c == '{') { depth = 1; start = i }
                '}', ']' -> if (depth > 0 && --depth == 0) runCatching { JSONObject(json.substring(start, i + 1)) }.onSuccess { rows += it }
            }
            i++
        }
        return rows
    }
}
