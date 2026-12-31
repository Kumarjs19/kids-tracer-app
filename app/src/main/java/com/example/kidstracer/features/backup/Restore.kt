package com.example.kidstracer.features.backup

import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.Record
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.features.worksheet.engine.AssignmentStore
import org.json.JSONArray

/** How much practice there is for a child, and when the last of it was. 0 when there is none. */
data class Practice(val count: Int, val lastMs: Long) {
    companion object { fun of(all: List<Record>, id: String) = all.filter { it.studentId == id }.let { m -> Practice(m.size, m.maxOfOrNull { it.timestampMs } ?: 0L) } }
}

/** A child who is on this phone and in the backup. What the phone has is replaced. */
data class Replaced(val name: String, val phone: Practice, val backup: Practice) {
    /** Practice on this phone that the backup does not know would be lost. */
    val losesNewer get() = phone.lastMs > backup.lastMs
}

/**
 * What a restore will do, worked out before anything is touched, so that a grown-up can read it first.
 * Children who are only on this phone are not touched. Children who are also in the backup go back to what the backup has.
 */
data class RestorePlan(
    val replaced: List<Replaced>,
    /** Names of children who come from the backup, as they will be called here. */
    val added: List<String>,
    val untouched: List<String>,
    /** Old name to new name, for a child whose name another child on this phone already has. */
    val renamed: List<Pair<String, String>>,
    /** Ids of the children who come from the backup: their photos are replaced too. */
    val children: Set<String>,
    /** The empty "Student 1" that a new phone starts with and that has never been used. It makes room. */
    val starter: String?,
    /** All changes to the saved values. Null removes one. */
    val changes: Map<String, Any?>,
    /** The named worksheets of the phone and the backup together, or null when there is nothing to add. */
    val sheets: String?,
) {
    /** Whether a grown-up would read the same as in [other]. */
    fun says(other: RestorePlan) = replaced == other.replaced && added == other.added && untouched == other.untouched && renamed == other.renamed
}

object Restore {
    /** Unfinished sheets. Each child has a list under this name and their id; older versions had one list for all children, without an id. */
    const val K_PAGES = "saved_work_v1"
    const val K_WRITING = "writing_v1"
    private val ID = Regex("[A-Za-z0-9-]{1,64}")
    private val SHARED = setOf(ProgressRepository.K_STUDENTS, ProgressRepository.K_CURRENT, ProgressRepository.K_RECORDS, ClassRepository.K_ASSIGN, ClassRepository.K_SUBS, K_PAGES)

    private fun ownedBy(key: String, id: String) = key.endsWith("_$id") && key !in SHARED && BackupFile.travels(key)
    private fun Map<String, Any>.text(key: String) = this[key] as? String
    private fun pages(json: String?) = json?.let(JsonRows::readable).orEmpty()

    /** Null when the backup has no child in it. [problem] tells why a plan cannot be carried out. */
    fun plan(phone: Map<String, Any>, phoneSheets: String?, backup: BackupContent): RestorePlan? {
        val there = ProgressRepository.decodeStudents(backup.values.text(ProgressRepository.K_STUDENTS)).filter { ID.matches(it.id) }.distinctBy { it.id }
        if (there.isEmpty()) return null
        val ids = there.map { it.id }.toSet()
        val here = ProgressRepository.decodeStudents(phone.text(ProgressRepository.K_STUDENTS))
        val hereRecords = ProgressRepository.decodeRecords(phone.text(ProgressRepository.K_RECORDS))
        val thereRecords = ProgressRepository.decodeRecords(backup.values.text(ProgressRepository.K_RECORDS)).filter { it.studentId in ids }
        val hereSent = ClassRepository.decodeSubmissions(phone.text(ClassRepository.K_SUBS))
        val herePages = pages(phone.text(K_PAGES))

        val starter = here.singleOrNull()?.takeIf { s ->
            s.id !in ids && s == Student(s.id, "Student 1") && hereRecords.none { it.studentId == s.id } && hereSent.none { it.studentId == s.id } && herePages.none { it.optString("who") == s.id } &&
                // The day's plan and the time of the last news are made by the app itself.
                phone.keys.none { ownedBy(it, s.id) && !it.startsWith("day_plan_") && !it.startsWith("notices_seen_") }
        }
        val stay = here.filter { it.id !in ids && it != starter }
        val taken = stay.map { it.name.lowercase() }.toMutableSet()
        val renamed = mutableListOf<Pair<String, String>>()
        val incoming = there.map { s ->
            var name = s.name; var n = 2
            while (!taken.add(name.lowercase())) name = "${s.name.take(20)} ${n++}"
            if (name != s.name) renamed += s.name to name
            s.copy(name = name)
        }.associateBy { it.id }
        val students = here.filter { it != starter }.map { incoming[it.id] ?: it } + incoming.values.filter { s -> here.none { it.id == s.id } }
        val known = students.map { it.id }.toSet()

        val changes = LinkedHashMap<String, Any?>()
        val gone = ids + listOfNotNull(starter?.id)
        phone.keys.filter { k -> gone.any { ownedBy(k, it) } }.forEach { changes[it] = null }
        backup.values.forEach { (k, v) -> if (k !in SHARED && BackupFile.travels(k) && (ids.any { ownedBy(k, it) } || k !in phone)) changes[k] = v }

        changes[ProgressRepository.K_STUDENTS] = ProgressRepository.encodeStudents(students)
        val current = phone.text(ProgressRepository.K_CURRENT)?.takeIf { it in known } ?: backup.values.text(ProgressRepository.K_CURRENT)?.takeIf { it in known } ?: students.first().id
        changes[ProgressRepository.K_CURRENT] = current
        changes[ProgressRepository.K_RECORDS] = ProgressRepository.encodeRecords((hereRecords.filter { it.studentId !in gone } + thereRecords).sortedBy { it.timestampMs }.takeLast(ProgressRepository.MAX_RECORDS))
        // Removing a child also takes the name off the assignments that stay. A child who comes back gets those assignments back.
        val back = ids - here.map { it.id }.toSet(); val allThere = ClassRepository.decodeAssignments(backup.values.text(ClassRepository.K_ASSIGN))
        val named = allThere.associate { a -> a.id to a.studentIds.filter { it in back } }
        val given = ClassRepository.decodeAssignments(phone.text(ClassRepository.K_ASSIGN)).map { a -> a.copy(studentIds = (a.studentIds + named[a.id].orEmpty()).distinct()) }
        val givenThere = allThere.filter { a -> given.none { it.id == a.id } }.map { a -> a.copy(studentIds = a.studentIds.filter { it in known }) }
        changes[ClassRepository.K_ASSIGN] = ClassRepository.encodeAssignments((given + givenThere).sortedBy { it.createdMs }.takeLast(ClassRepository.MAX_ASSIGNMENTS))
        val sentThere = ClassRepository.decodeSubmissions(backup.values.text(ClassRepository.K_SUBS)).filter { it.studentId in ids }
        changes[ClassRepository.K_SUBS] = ClassRepository.encodeSubmissions(ClassRepository.fit((hereSent.filter { it.studentId !in gone } + sentThere).sortedBy { it.submittedMs }))
        val sharedPages = JSONArray(herePages.filter { it.optString("who") !in gone } + pages(backup.values.text(K_PAGES)).filter { it.optString("who") in ids })
        if (sharedPages.length() > 0) changes[K_PAGES] = sharedPages.toString() else if (K_PAGES in phone) changes[K_PAGES] = null

        val mySheets = AssignmentStore.decode(phoneSheets)
        val more = AssignmentStore.decode(backup.sheets).filter { s -> mySheets.none { it.title.equals(s.title, ignoreCase = true) } }
        return RestorePlan(
            replaced = here.filter { it.id in ids }.map { Replaced(it.name, Practice.of(hereRecords, it.id), Practice.of(thereRecords, it.id)) },
            added = incoming.values.filter { s -> here.none { it.id == s.id } }.map { it.name },
            untouched = stay.map { it.name }, renamed = renamed, children = ids, starter = starter?.id, changes = changes,
            sheets = if (more.isEmpty()) null else AssignmentStore.encode(mySheets + more),
        )
    }

    /** What the grown-up reads after a restore. Nothing that could not be saved goes unsaid. */
    fun done(names: String, photosMissing: Int, sheetsSaved: Boolean) = "Restored: $names." +
        (if (photosMissing > 0) " $photosMissing photos could not be saved." else "") +
        if (sheetsSaved) "" else " The worksheets saved by name could not be added. Is there room left on this phone?"

    /** A sentence for the grown-up when the phone has no room for all the children, or null. */
    fun problem(p: RestorePlan): String? = (p.replaced.size + p.added.size + p.untouched.size).let { n ->
        if (n > ProgressRepository.MAX_STUDENTS) "Together that would be $n children, and this phone holds up to ${ProgressRepository.MAX_STUDENTS}. Remove some first. Nothing was changed." else null
    }
}
