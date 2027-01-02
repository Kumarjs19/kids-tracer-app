package com.example.kidstracer.features.backup

import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.learning.LessonOutcome
import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.learning.RewardBook
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.mathteacher.data.ParentPin
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.AssignmentStore
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.worksheet.engine.WritingBook
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** All children in here are invented. */
class BackupTest {
    private val folder = java.nio.file.Files.createTempDirectory("backup").toFile()
    @After fun tidy() { folder.deleteRecursively() }
    private val file = File(folder, "b.zip")
    private val spec = AssignmentSpec(title = "A-Z", input = "A-Z")
    private var clock = 1_000L

    private fun work(s: KeyValueStore, id: String, times: Int = 1) {
        repeat(times) { ProgressRepository(s, now = { clock++ }).record(Activity.LESSON, "letter:A", 2, 3, id) }
        MasteryTracker(s).apply(id, LessonOutcome("letter:A", listOf(true), 0, true))
        RewardBook(s).lessonFinished(id, "letter:A", "attempt-$times")
        SavedWork(s) { clock++ }.savePaper(id, spec, listOf(listOf(SketchStroke(listOf(Pt(1f, 2f), Pt(3f, 4f)), 1L, 2f))))
        SavedWork(s).list(id) // waits until the page is written
        WritingBook(s).run { finish(id, "lines"); add(id, 'a', 90, 0); keepInk(id, "lines", listOf(SketchStroke(listOf(Pt(1f, 2f), Pt(3f, 4f)), 1L, 2f))) }
        val a = ClassRepository(s, now = { clock++ }).assign(spec, "", listOf(id), "")!!
        ClassRepository(s, now = { clock++ }).submit(a.id, id, emptyList())
    }
    private fun child(s: KeyValueStore, name: String, id: String) = ProgressRepository(s, newId = { id }).run {
        if (s.getString("students_v1") == null) saveProfile(current().id, name, "Grade 1", "", "") else saveProfile(null, name, "Grade 1", "", "")
    }.student!!.id
    private fun backup(s: MemoryStore, sheets: String? = null, photos: List<BackupPhoto> = emptyList()): BackupCheck.Good {
        file.outputStream().use { BackupFile.write(it, BackupContent(77L, s.m, sheets), photos) }
        return BackupFile.check(file) as BackupCheck.Good
    }
    private fun MemoryStore.restore(b: BackupCheck.Good) = Restore.plan(m, null, b.content)!!.also { change(it.changes) }
    private fun of(s: MemoryStore, id: String) = s.m.filterKeys { id in it }

    @Test fun aNewPhoneGetsEverythingBack() {
        val old = MemoryStore(); val a = child(old, "Asha", "aaaaaaaa"); val b = child(old, "ರವಿ", "bbbbbbbb"); work(old, a); work(old, b, 2)
        ParentPin(old, { 0L }).set("1234"); ParentPin(old, { 0L }, place = ParentPin.TEACHER).set("5678"); old.putString("install_id", "secret-install"); old.putString("server_url", "http://elsewhere"); old.putInt("voice_attempt_log_on", 1); old.putString("voice_attempt_log", "[]")
        val photo = ByteArray(5000) { (it * 7).toByte() }
        val good = backup(old, AssignmentStore.encode(listOf(spec)), listOf(BackupPhoto(a, "puppet") { photo.inputStream() }))
        assertEquals(77L, good.content.madeMs)
        assertArrayEquals(photo, good.photos.single().open().use { it.readBytes() })
        assertTrue("the PIN, the server and permissions stay behind", good.content.values.keys.none { it.startsWith("parent_pin") || it.startsWith("teacher_pin") || it.startsWith("voice_") || it == "install_id" || it == "server_url" })

        val phone = MemoryStore(); ProgressRepository(phone).current(); ParentPin(phone, { 0L }).set("9999"); val pin = phone.m["parent_pin_hash"]
        val plan = phone.restore(good)
        assertEquals(listOf("Asha", "ರವಿ"), plan.added); assertTrue(plan.starter != null && plan.replaced.isEmpty() && plan.untouched.isEmpty())
        assertEquals(listOf("Asha", "ರವಿ"), ProgressRepository(phone).students().map { it.name })
        assertEquals("every value of a child is back", old.m.filterKeys(BackupFile::travels).keys, phone.m.filterKeys(BackupFile::travels).keys)
        for (id in listOf(a, b)) assertEquals(of(old, id), of(phone, id))
        assertEquals(ProgressRepository(old).records(), ProgressRepository(phone).records())
        assertEquals(ClassRepository(old).submissions(), ClassRepository(phone).submissions()); assertEquals(ClassRepository(old).assignments(), ClassRepository(phone).assignments())
        assertEquals(1, SavedWork(phone).list(b).size); assertEquals(pin, phone.m["parent_pin_hash"])
        assertEquals("A-Z", AssignmentStore.decode(Restore.plan(phone.m, null, good.content)!!.sheets).single().title)
        assertNull("a sheet of the same name stays as it is", Restore.plan(phone.m, AssignmentStore.encode(listOf(spec.copy(title = "a-z"))), good.content)!!.sheets)
    }

    @Test fun aChildOnBothGoesBackAndTheOthersAreNotTouched() {
        val phone = MemoryStore(); val a = child(phone, "Asha", "aaaaaaaa"); work(phone, a)
        val good = backup(phone); val then = of(phone, a)
        val b = child(phone, "Ravi", "bbbbbbbb"); work(phone, b, 3); work(phone, a, 4)
        ProgressRepository(phone).select(b)
        val others = of(phone, b); val hisRecords = ProgressRepository(phone).records(b); val hisWork = ClassRepository(phone).submissions().filter { it.studentId == b }
        val plan = phone.restore(good)
        val r = plan.replaced.single()
        assertEquals("Asha", r.name); assertEquals(5, r.phone.count); assertEquals(1, r.backup.count); assertTrue(r.losesNewer)
        assertEquals(listOf("Ravi"), plan.untouched); assertTrue(plan.added.isEmpty() && plan.starter == null)
        assertEquals(then, of(phone, a)); assertEquals(1, ProgressRepository(phone).records(a).size); assertEquals(1, ClassRepository(phone).submissions().count { it.studentId == a })
        assertEquals(others, of(phone, b)); assertEquals(hisRecords, ProgressRepository(phone).records(b)); assertEquals(hisWork, ClassRepository(phone).submissions().filter { it.studentId == b })
        assertEquals("who is practising does not change", b, ProgressRepository(phone).current().id); assertEquals(1, SavedWork(phone).list(b).size)
        val once = phone.m.toMap(); phone.restore(good); assertEquals("a second time changes nothing", once, phone.m)
    }

    /** Removing a child takes the name off every assignment. A restore puts it back, also on assignments that stayed on the phone. */
    @Test fun aRemovedChildGetsTheAssignmentsBack() {
        val phone = MemoryStore(); val a = child(phone, "Asha", "aaaaaaaa"); val b = child(phone, "Ravi", "bbbbbbbb"); var n = 0
        val desk = ClassRepository(phone, now = { clock++ }, newId = { "work${n++}" })
        val both = desk.assign(spec, "", listOf(a, b), "")!!; val hers = desk.assign(spec, "", listOf(a), "")!!; val grade = desk.assign(spec, "Grade 1", emptyList(), "")!!
        fun seen(id: String) = ProgressRepository(phone).students().first { it.id == id }.let { s -> desk.assignments().filter { it.appliesTo(s) }.map { it.id }.toSet() }
        val good = backup(phone); val before = desk.assignments().map { it.copy(studentIds = it.studentIds.sorted()) }
        desk.removeStudent(a); ProgressRepository(phone).deleteStudent(a)
        val later = desk.assign(spec, "", listOf(b), "")!!
        phone.restore(good)
        assertEquals(setOf(both.id, hers.id, grade.id), seen(a)); assertEquals(setOf(both.id, grade.id, later.id), seen(b))
        assertEquals(before, desk.assignments().filter { it.id != later.id }.map { it.copy(studentIds = it.studentIds.sorted()) })
        // Who has never left the phone keeps what the teacher has decided since the backup.
        phone.putString("class_assignments_v1", ClassRepository.encodeAssignments(desk.assignments().map { if (it.id == both.id) it.copy(studentIds = listOf(b)) else it }))
        phone.restore(good); assertEquals(setOf(hers.id, grade.id), seen(a))
    }

    /** The battery runs out before the first, the second or the third file is written. The phone has everything from before or everything from after, never a mix, and a second try brings all. */
    @Test fun aRestoreThatStopsHalfwayCanBeDoneAgain() {
        val old = MemoryStore(); val a = child(old, "Asha", "aaaaaaaa"); work(old, a, 2); val good = backup(old)
        for (stopAt in 0..2) {
            val aside = SetAside(File(folder, "aside$stopAt")); val main = MemoryStore(); val copy = MemoryStore(); val pages = MemoryStore()
            fun start() = KeptStore(main, SplitStore(copy, mapOf("saved_work_v1" to pages)), aside) { clock++ }
            val phone = start(); val b = "bbbbbbbb"; ProgressRepository(phone, newId = { b }).let { it.saveProfile(it.current().id, "Ravi", "Grade 1", "", "") }
            work(phone, b); val his = phone.all()
            listOf(copy, pages, main)[stopAt].stop = true
            assertTrue("stops", runCatching { phone.change(Restore.plan(phone.all(), null, good.content)!!.changes, wait = true) }.isFailure)
            listOf(copy, pages, main).forEach { it.stop = false }
            val again = start()
            // Only the original was missing: the restore is finished. Before that it has not happened, and no page of it is left in any file.
            val done = stopAt == 2
            assertEquals("stopped at $stopAt: the child on the phone is still there", if (done) listOf("Ravi", "Asha") else listOf("Ravi"), ProgressRepository(again).students().map { it.name })
            assertEquals(his.filterKeys { b in it }, again.all().filterKeys { b in it }); assertEquals(if (done) 2 else 1, ClassRepository(again).submissions().size)
            if (!done) for (s in listOf(copy, pages, main)) assertTrue(s.m.keys.none { a in it })
            again.change(Restore.plan(again.all(), null, good.content)!!.changes, wait = true)
            assertEquals(listOf("Ravi", "Asha"), ProgressRepository(again).students().map { it.name })
            assertEquals(of(old, a), again.all().filterKeys { a in it }); assertEquals(his.filterKeys { b in it }, again.all().filterKeys { b in it })
            assertEquals(2, ProgressRepository(again).records(a).size); assertTrue(aside.notes().isEmpty())
        }
    }

    /** Older versions kept the unfinished sheets of all children in one list. */
    @Test fun sheetsInTheOldSharedListComeBackToo() {
        fun MemoryStore.asBefore() = apply {
            val keys = m.keys.filter { it.startsWith("saved_work_v1_") }
            m["saved_work_v1"] = org.json.JSONArray(keys.flatMap { JsonRows.readable(m.remove(it) as String) }).toString()
        }
        val old = MemoryStore(); val a = child(old, "Asha", "aaaaaaaa"); work(old, a)
        val good = backup(old.asBefore())
        val phone = MemoryStore(); child(phone, "Asha", a); val b = child(phone, "Ravi", "bbbbbbbb"); work(phone, a); work(phone, b)
        phone.restore(good)
        assertEquals(1, SavedWork(phone).list(a).size); assertEquals(1, SavedWork(phone).list(b).size)
        val still = MemoryStore(); child(still, "Asha", a); child(still, "Ravi", b); work(still, a); work(still, b); still.asBefore()
        val fresh = MemoryStore(); child(fresh, "Asha", a); work(fresh, a)
        still.restore(backup(fresh))
        assertEquals("not twice", 1, SavedWork(still).list(a).size); assertEquals(1, SavedWork(still).list(b).size)
        assertEquals("The unfinished worksheets", RepairWords.of(SetAsideNote(file, 1L, "saved_work_v1_$a", Repair.COPY, false)).substringBefore(" was"))
    }

    @Test fun twoChildrenWithOneNameAreKeptApart() {
        val old = MemoryStore(); child(old, "Asha", "aaaaaaaa")
        val phone = MemoryStore(); val here = child(phone, "asha", "cccccccc"); work(phone, here)
        val plan = phone.restore(backup(old))
        assertEquals(listOf("Asha" to "Asha 2"), plan.renamed); assertEquals(listOf("asha", "Asha 2"), ProgressRepository(phone).students().map { it.name })
        // "Student 1" makes room only when nobody has ever used it.
        val used = MemoryStore(); val s = ProgressRepository(used).current().id; ProgressRepository(used).record(Activity.QUIZ, "ADD", 1, 1, s)
        assertEquals(listOf("Student 1"), Restore.plan(used.m, null, backup(old).content)!!.untouched)
    }

    @Test fun aCutOrChangedFileIsRefused() {
        val old = MemoryStore(); work(old, child(old, "Asha", "aaaaaaaa"))
        backup(old, photos = listOf(BackupPhoto("aaaaaaaa", "puppet") { ByteArray(300) { it.toByte() }.inputStream() }))
        val whole = file.readBytes()
        for (cut in 0 until whole.size) { file.writeBytes(whole.copyOf(cut)); assertTrue("cut at $cut", BackupFile.check(file) is BackupCheck.Bad) }
        // A flipped byte is refused, or it sits where a zip keeps nothing that matters (a date) and the data is the same.
        val want = run { file.writeBytes(whole); (BackupFile.check(file) as BackupCheck.Good).content }
        for (at in whole.indices) { file.writeBytes(whole.copyOf().also { it[at] = (it[at].toInt() xor 0x41).toByte() }); (BackupFile.check(file) as? BackupCheck.Good)?.let { assertEquals("byte $at", want, it.content) } }
        file.writeText("just a letter"); assertTrue("not a Kids Tracer backup" in (BackupFile.check(file) as BackupCheck.Bad).why)
    }

    @Test fun aFileMadeToDoHarmCannotReachThePinOrOtherFolders() {
        val bad = MemoryStore()
        bad.putString("students_v1", """[{"id":"hash","name":"X"},{"id":"../../x","name":"Y"},{"id":"dddddddd","name":"Z"}]""")
        bad.putString("mastery_v1_hash", "[]")
        val phone = MemoryStore(); child(phone, "Asha", "aaaaaaaa"); ParentPin(phone, { 0L }).set("1234")
        val content = BackupContent(1L, bad.m + ("parent_pin_hash" to "mine") + ("server_url" to "http://elsewhere"), null)
        val plan = Restore.plan(phone.m, null, content)!!
        assertEquals(setOf("hash", "dddddddd"), plan.children)
        phone.change(plan.changes)
        assertTrue(ParentPin(phone, { 0L }).verify("1234")); assertFalse("server_url" in phone.m)
        java.util.zip.ZipOutputStream(file.outputStream()).use { z -> listOf("data.json", "photos/../../x.jpg", "parts.json").forEach { z.putNextEntry(java.util.zip.ZipEntry(it)); z.write("{}".toByteArray()); z.closeEntry() } }
        assertTrue(BackupFile.check(file) is BackupCheck.Bad)
    }

    @Test fun aBackupWithoutChildrenOrWithTooManyIsRefused() {
        assertNull(Restore.plan(emptyMap(), null, BackupContent(1L, mapOf("students_v1" to "[]"), null)))
        fun many(from: Int, n: Int) = mapOf("students_v1" to ProgressRepository.encodeStudents((from until from + n).map { com.example.kidstracer.features.progress.Student("id$it", "Child $it") }))
        assertNull(Restore.problem(Restore.plan(many(0, 20), null, BackupContent(1L, many(100, 20), null))!!))
        assertTrue("41 children" in Restore.problem(Restore.plan(many(0, 21), null, BackupContent(1L, many(100, 20), null))!!)!!)
    }
}
