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

    /** Takes a change back: every file gets [old] again, also when another one cannot be written. */
    fun undo(old: Map<String, Any?>) { change(old, wait = true) }

    /** Puts the files right at the start of the app. When the one that decides cannot be written, the others stay too, and the next start finds the same. */
    fun mend(changes: Map<String, Any?>): Boolean = change(changes, wait = true)

    /** The number of the latest change that the file with this key has, when that file has a number of its own. */
    fun reached(key: String): Long? = null

    /** The highest number in any of the files. */
    fun highest(): Long = 0

    /** The text of the file behind this store, for when the phone could not read it. */
    fun raw(): String? = null
}

/**
 * Keeps a second copy of everything that is saved, and checks lists before they are used.
 *
 * The rest of the app reads a list that is broken as an empty one, and the next save would then write over it. So a value that cannot be
 * read never leaves this class: the text is put aside first, and then the second copy takes its place, or whatever can still be read.
 *
 * The copy is always written before the original. Every change has a number, which is saved with it in every file. So the next start knows
 * which file has what: changes that reached the whole copy are finished in the original. When only a part of the copy has them, none of
 * them is used: the original stays as it is, and what the copy had is put aside. So there is always the whole state after one of the
 * changes. Something that was deleted does not come back, and an old copy never replaces newer work.
 *
 * Putting the files right can fail too, when the phone has no room. Then the app goes on with the right state in memory, and since the
 * [log] keeps every change until the original is known to be on the phone, the next start does the same again.
 */
class KeptStore(
    private val main: WholeStore, private val copy: WholeStore, val aside: SetAside,
    /** After changes to this many different values the original is made sure of, so that the [log] starts from nothing again. */
    private val most: Int = MOST,
    private val nameOf: (String) -> String = { ChangeLog.nameOf(it) },
    private val now: () -> Long = { System.currentTimeMillis() },
) : KeyValueStore {
    /** The very text that was found whole, by key, so that each one is checked once and not at every read. */
    private val whole = ConcurrentHashMap<String, String>()

    /** Whose short number it is, for every value that there is. */
    private val owners = HashMap<String, String>()
    /** Short numbers that two values have. */
    private val shared = HashSet<String>()
    private var limit = most

    /** The changes that the original may not have on the disk yet. See [ChangeLog]. */
    private var log = open()

    /** Once for each start of the app: puts back what one of the two files has lost. Gives the changes that still wait for the original. */
    private fun open(): ChangeLog {
        val m = main.all(); val c = copy.all()
        val known = MARK in m; val copied = MARK in c
        val old = ChangeLog.read(m[LOG]); val new = ChangeLog.read(c[LOG])
        (m.keys + c.keys).forEach(::own)
        // A number is never used twice, also not that of a change that did not get far.
        val last = maxOf(old.last, new.last, copy.highest())
        if (!known && copied && m.isEmpty()) {
            // The phone could not read the file and starts with an empty one.
            aside.keep(FILE, main.raw().orEmpty(), Repair.COPY, now())
            val done = main.change(mapOf(LOG to ChangeLog.NONE) + c, wait = true)
            return if (done) ChangeLog(last) else ChangeLog(last, new.changes, new.unclear)
        }
        if (!known && m.isEmpty()) main.raw()?.takeIf { "<string" in it }?.let { aside.keep(FILE, it, Repair.LOST, now()) }
        if (known && copied) {
            var done = true
            // Before the changes had numbers, a value that only the copy had was one that did not reach the original.
            val changed = (if (LOG in m) emptyMap() else c - m.keys + (LOG to ChangeLog.NONE)) + if (new.last > old.last) finish(m, c, old.last, new) else emptyMap()
            if (changed.isNotEmpty()) done = main.change(changed, wait = true)
            val now = m.toMutableMap().apply { changed.forEach { (k, v) -> if (v == null) remove(k) else put(k, v) } }
            // From here on the original decides. Only a value in it that cannot be read stays different: it is repaired when it is needed.
            val same = now.filter { (k, v) -> c[k] != v && (k !in c || v !is String || k == LOG || readable(k, v)) }
            val less = (c - now.keys).mapValues { null }
            // When this fails, the numbers still tell the next start which of the files are behind.
            if (same.isNotEmpty() || less.isNotEmpty()) copy.mend(same + less + (LOG to now[LOG]))
            return if (done) ChangeLog(last) else ChangeLog(last, new.changes, new.unclear)
        }
        val number = mapOf(MARK to 1, LOG to (m[LOG] ?: ChangeLog.NONE))
        copy.change((c.keys - m.keys).associateWith { null } + m + number)
        if (!known || LOG !in m) main.change(number)
        return ChangeLog(last)
    }

    /**
     * What the copy [c] knows and the original [m] does not, because the app stopped between the two files, or the original could not be
     * written. It is all or nothing: a sent worksheet without its pages would be worse than one that was not sent yet.
     */
    private fun finish(m: Map<String, Any>, c: Map<String, Any>, from: Long, new: ChangeLog): Map<String, Any?> {
        val names = (m.keys + c.keys - LOG - MARK).groupBy(nameOf); val changed = linkedMapOf<String, Any?>()
        var whole = !new.unclear
        new.changes.filterValues { it.number > from }.forEach { (name, change) ->
            // Without the key nobody has the value: it is gone, or it is missing in the copy.
            val keys = names[name] ?: run { if (!change.deleted) whole = false; return@forEach }
            // Two values with one short number: nobody can say which of them was changed, so nothing is guessed.
            if (keys.size > 1) { keys.forEach { changed[it] = c[it] }; whole = false; return@forEach }
            val key = keys.single(); val v = c[key]
            changed[key] = v
            val there = copy.reached(key)?.let { it >= change.number && it <= new.last } ?: true
            if (!there || change.deleted != (v == null) || (v is String && !readable(key, v))) whole = false
        }
        if (whole) return changed + (LOG to c[LOG])
        val text = JSONObject(changed.filter { (k, v) -> v != null && v != m[k] }).toString()
        // The same again after a start that could not write either is not told twice.
        if (aside.notes().none { it.key == FILE && runCatching { it.file.readText() }.getOrNull() == text }) aside.keep(FILE, text, Repair.PART, now())
        return emptyMap()
    }

    /** False when another value has, or had, the same short number. */
    private fun own(key: String): Boolean = nameOf(key).let { n -> if (owners.getOrPut(n) { key } != key) shared += n; n !in shared }

    /**
     * Waits until everything is on the phone, in the original. False when the phone has no room.
     * After that no change can be undone any more by a stop or by a full phone.
     */
    override fun settle(): Boolean = synchronized(this) {
        // With a new number, because Android 7 says yes without writing when nothing is different, also after a write that failed.
        log = ChangeLog(log.last + 1, log.changes, log.unclear)
        main.change(mapOf(LOG to log.write()), wait = true).also(::settled)
    }

    private fun settled(done: Boolean) {
        if (done) log = ChangeLog(log.last)
        // A phone without room is not asked at every change. Until it has room, every change stays in the log, however long that gets.
        limit = log.changes.size + most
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

    override fun putString(key: String, value: String) = synchronized(this) { change(mapOf(key to value)); whole[key] = value }
    override fun getInt(key: String, default: Int) = main.getInt(key, default)
    override fun putInt(key: String, value: Int) { change(mapOf(key to value)) }
    override fun getLong(key: String, default: Long) = main.getLong(key, default)
    override fun putLong(key: String, value: Long) { change(mapOf(key to value)) }
    override fun remove(key: String) { change(mapOf(key to null)) }

    override fun <T> together(block: (KeyValueStore) -> T): T {
        val held = HeldChanges(this)
        val result = block(held)
        if (held.changes.isNotEmpty()) change(held.changes)
        return result
    }

    override fun surely(block: (KeyValueStore) -> Unit): Boolean = HeldChanges(this).let { held -> block(held); change(held.changes, wait = true) }

    /**
     * Writes everything in one go; null removes a key. With [wait] the answer says whether it is really on the phone, in both files.
     * When one of them could not be written, both go back to what they had. If the phone refuses that in both, the next start still
     * finds all of the change or nothing of it.
     */
    fun change(changes: Map<String, Any?>, wait: Boolean = false): Boolean = synchronized(this) {
        val before = log
        val old = if (wait) main.all().let { m -> changes.keys.associateWith { m[it] } } else emptyMap()
        val clash = changes.keys.count { !own(it) } > 0
        log = before.and(changes, clash, nameOf)
        val new = changes + (LOG to log.write())
        if (copy.change(new, wait)) {
            val sure = wait || log.unclear || log.changes.size >= limit
            val done = main.change(new, sure)
            if (sure && (done || !wait)) settled(done)
            if (done || !wait) return true
        }
        // Taking it back is a change with a number of its own, so that it counts as the newer one, also when only one file gets it.
        log = ChangeLog(log.last, before.changes, log.unclear).and(old, clash, nameOf)
        main.undo(old + (LOG to log.write())); copy.undo(old + (LOG to log.write()))
        false
    }

    /** Everything that is saved, with broken values already repaired. */
    fun all(): Map<String, Any> {
        main.all().forEach { (k, v) -> if (v is String) getString(k) }
        return main.all() - MARK - LOG
    }

    override fun forgetSetAside(words: List<String>?) = if (words == null) aside.forgetAll() else aside.forget(words)

    companion object {
        /** Says that a file has been in use, so that an empty one is known to be a lost one. */
        const val MARK = "kept_twice"
        /** Where the [ChangeLog] is saved. It begins like [MARK], so that it stays out of a backup too. */
        const val LOG = "kept_twice_log"
        /** More different values than one sitting changes, and about 5 kB of log. */
        const val MOST = 200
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
 * The number of the last change, and for each value that was changed since the original was last known to be on the disk, the number of its
 * latest change and whether that deleted it. There is one entry for a value, however often it changes, so nothing ever has to be left out.
 * [unclear] means that two values with the same short number were changed. Then the log cannot say which, and is not used.
 * The names of the values are not in it, only a short number made from each: some names hold the id of a child, and that must not stay
 * behind when the child is removed.
 */
internal class ChangeLog(val last: Long, val changes: Map<String, Change> = emptyMap(), val unclear: Boolean = false) {
    class Change(val number: Long, val deleted: Boolean)

    fun and(values: Map<String, Any?>, clash: Boolean = false, name: (String) -> String = { nameOf(it) }) =
        ChangeLog(last + 1, changes + values.map { (k, v) -> name(k) to Change(last + 1, v == null) }, unclear || clash)

    fun write() = "$last${if (unclear) "!" else ""};" + changes.entries.joinToString(",") { (name, c) -> "${c.number}:${if (c.deleted) "-" else ""}$name" }

    companion object {
        /** Before the first change. */
        const val NONE = "0;"

        fun read(v: Any?): ChangeLog = runCatching {
            val (last, all) = (v as String).split(";")
            ChangeLog(last.removeSuffix("!").toLong(), all.split(",").filter(String::isNotEmpty).associate {
                val name = it.substringAfter(":"); name.removePrefix("-") to Change(it.substringBefore(":").toLong(), name.startsWith("-"))
            }, last.endsWith("!"))
        }.getOrDefault(ChangeLog(0))

        /** The same for the same name on every phone (FNV-1a, 64 bits). */
        fun nameOf(key: String): String = key.fold(-0x340d631b7bdddcdbL) { h, c -> (h xor c.code.toLong()) * 0x100000001b3L }.toULong().toString(36)
    }
}

/**
 * The second copy. Values with whole pages of writing in them go to files of their own, because Android writes the whole file
 * again for every change, also when it is only one answer in a lesson. [big] holds the start of such keys.
 * [rest] is written last and has the [ChangeLog] in it. Each of the others gets the number of the change with every write, so that
 * the next start can see when one of them is behind, or ahead.
 */
class SplitStore(private val rest: WholeStore, private val big: Map<String, WholeStore>) : WholeStore {
    private val files = big.values.toSet()
    private fun at(key: String) = big.entries.firstOrNull { key.startsWith(it.key) }?.value ?: rest
    override fun getString(key: String) = at(key).getString(key)
    override fun putString(key: String, value: String) = at(key).putString(key, value)
    override fun getInt(key: String, default: Int) = at(key).getInt(key, default)
    override fun putInt(key: String, value: Int) = at(key).putInt(key, value)
    override fun getLong(key: String, default: Long) = at(key).getLong(key, default)
    override fun putLong(key: String, value: Long) = at(key).putLong(key, value)
    override fun remove(key: String) = at(key).remove(key)
    override fun all(): Map<String, Any> = files.fold(rest.all()) { m, s -> m + (s.all() - NUMBER) }

    override fun change(changes: Map<String, Any?>, wait: Boolean): Boolean = parts(changes).all { (s, e) -> s.change(e, wait) }
    override fun mend(changes: Map<String, Any?>): Boolean = parts(changes).asReversed().all { (s, e) -> s.change(e, wait = true) }
    override fun undo(old: Map<String, Any?>) = parts(old).forEach { (s, e) -> s.change(e, wait = true) }

    /** The change for each file, [rest] last. */
    private fun parts(changes: Map<String, Any?>): List<Pair<WholeStore, Map<String, Any?>>> {
        val number = changes[KeptStore.LOG]?.let { mapOf(NUMBER to ChangeLog.read(it).last) }.orEmpty()
        return changes.entries.groupBy { at(it.key) }.toList().sortedBy { it.first === rest }
            .map { (s, e) -> s to e.associate { it.key to it.value } + if (s === rest) emptyMap() else number }
    }

    override fun reached(key: String): Long? = at(key).takeIf { it !== rest }?.getLong(NUMBER, -1)
    override fun highest(): Long = files.maxOfOrNull { it.getLong(NUMBER, 0) } ?: 0

    private companion object { const val NUMBER = "kept_twice_number" }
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
