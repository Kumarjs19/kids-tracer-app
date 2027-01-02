package com.example.kidstracer.features.backup

import com.example.kidstracer.features.accounts.ChildData
import com.example.kidstracer.features.accounts.Removal
import com.example.kidstracer.features.accounts.Removals
import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.learning.CraftPhotos
import com.example.kidstracer.features.learning.LessonOutcome
import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.data.Pt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Thousands of values, names that are mixed up, and a stop before and after every single write. All children are invented. */
class StressTest {
    private val folder = java.nio.file.Files.createTempDirectory("stress").toFile()
    @After fun tidy() { folder.deleteRecursively() }
    private val removals = Removals(java.io.File(folder, "removing"))
    private val aside = SetAside(File(folder, "aside")); private var clock = 1_000L
    private val photos = CraftPhotos(File(folder, "crafts"))

    /** The files of the app on one phone. [writes] counts every write to any of them, and [stop] ends the app at one of them. */
    private inner class Phone {
        val main = FlakyStore(); val rest = FlakyStore(); val sent = FlakyStore(); val pages = FlakyStore(); val files = listOf(main, rest, sent, pages)
        var writes = 0; var stop: Pair<Int, Write>? = null; var full: (FlakyStore) -> Boolean = { false }
        var most = KeptStore.MOST; var nameOf: (String) -> String = { ChangeLog.nameOf(it) }
        init { files.forEach { f -> f.fate = { writes++; val s = stop; if (s != null && writes == s.first) s.second else if (full(f)) Write.REFUSED else Write.DONE } } }
        fun open() = KeptStore(main, SplitStore(rest, mapOf("class_submissions_v1" to sent, "saved_work_v1" to pages, "writing_v1" to pages)), aside, most, nameOf) { clock++ }
        fun restart(): KeptStore { files.forEach { it.startAgain() }; writes = 0; return open() }
    }
    private fun log(s: WholeStore) = s.getString(KeptStore.LOG)!!

    // 1. Many different values.

    @Test fun thousandsOfDifferentValuesOnAPhoneWithoutRoom() {
        for (n in listOf(1_000, 5_000, 20_000)) {
            val p = Phone(); val store = p.open()
            store.change((0 until n).associate { "old_$it" to "[$it]" } + (0 until n / 10).associate { "saved_work_v1_$it" to "[$it]" }, wait = true)
            p.full = { it === p.main }
            val want = store.all().toMutableMap()
            (0 until n).chunked(50).forEach { some ->
                val change = some.associate { i -> when (i % 3) { 0 -> "old_$i" to null; 1 -> "old_$i" to "[${i + 1}]"; else -> "new_$i" to i as Any } } + some.filter { it < n / 10 }.associate { "saved_work_v1_$it" to if (it % 2 == 0) null else "[9$it]" }
                store.change(change); change.forEach { (k, v) -> if (v == null) want -= k else want[k] = v }
            }
            val size = log(p.rest).length; val entries = ChangeLog.read(log(p.rest)).changes.size
            assertEquals("no entry is left out", n + n / 10, entries); assertTrue("$size", size < 24 * entries)
            p.files.forEach { it.startAgain() }; p.full = { false }
            val t = System.nanoTime(); val again = p.open(); val ms = (System.nanoTime() - t) / 1_000_000
            assertEquals(want, again.all()); assertEquals(want, p.restart().all()); assertTrue(aside.notes().isEmpty())
            println("SCALE $n values + ${n / 10} pages changed while the original had no room: log $size bytes, $entries entries, ${"%.1f".format(size / entries.toDouble())} bytes each, recovery $ms ms")
            assertTrue("$ms ms", ms < 5_000)
        }
    }

    /** On a phone with room the log starts again after 200 values, so it stays small however many there are. */
    @Test fun withRoomTheLogStaysSmall() {
        val p = Phone(); val store = p.open(); var longest = 0
        repeat(10_000) { store.putInt("n_$it", it); longest = maxOf(longest, log(p.main).length) }
        println("SCALE 10000 values one by one with room: longest log $longest bytes"); assertTrue("$longest", longest < 24 * (KeptStore.MOST + 1))
        assertEquals(10_000, p.restart().all().size)
    }

    @Test fun anOrdinaryPhoneAsksAgainOnlyNowAndThenWhenItIsFull() {
        val p = Phone(); p.most = 10; val store = p.open(); p.full = { it === p.main }
        repeat(35) { store.putInt("n_$it", it) }; assertEquals(35, ChangeLog.read(log(p.rest)).changes.size)
        p.full = { false }; repeat(20) { store.putInt("m_$it", it) }; assertTrue(ChangeLog.read(log(p.rest)).changes.size <= 20)
        assertEquals(55, p.restart().all().size)
    }

    // 2. Two names with the same short number.

    /** Every name has the same number: the worst that can happen. Nothing is given to the wrong value, and what was confirmed stays. */
    @Test fun namesWithTheSameNumberAreNoticed() {
        val p = Phone(); p.nameOf = { "same" }; val store = p.open()
        store.change(mapOf("a" to "[1]", "b" to "[2]", "c" to "[3]"), wait = true); assertTrue(ChangeLog.read(log(p.main)).unclear)
        // With room each such change is made sure of at once.
        store.change(mapOf("a" to null)); store.change(mapOf("b" to "[22]")); assertEquals(mapOf<String, Any>("b" to "[22]", "c" to "[3]"), p.restart().all()); assertTrue(aside.notes().isEmpty())
        // Without room the change is not guessed: everything stays as it last was, and a grown-up is told.
        val third = p.restart(); p.full = { it === p.main }; third.change(mapOf("b" to null, "d" to "[4]")); p.full = { false }
        assertEquals(mapOf<String, Any>("b" to "[22]", "c" to "[3]"), p.restart().all()); assertTrue("[4]" in aside.notes().single().file.readText())
    }

    /** One pair only. The old way, a number alone, would have deleted or changed the wrong one of the two. */
    @Test fun oneMixedUpPairIsNoticedInEveryOrder() {
        for (first in listOf("left", "right")) for (gone in listOf(true, false)) {
            aside.forgetAll(); val p = Phone(); p.nameOf = { if (it == "left" || it == "right") "pair" else ChangeLog.nameOf(it) }; val store = p.open()
            store.change(mapOf("left" to "[1]", "right" to "[2]", "x" to "[3]"), wait = true); val before = store.all()
            p.restart().let { p.full = { f -> f === p.main }; it.change(mapOf(first to if (gone) null else "[9]")); it.putString("x", "[4]") }; p.full = { false }
            assertEquals("$first $gone", before, p.restart().all()); assertEquals(1, aside.notes().size)
        }
    }

    @Test fun realNamesHaveDifferentNumbers() {
        val ids = (0 until 50_000).map { "%08x".format(it * 85_899L) }
        val names = listOf("mastery_v1", "saved_work_v1", "writing_v1", "stickers_v1").flatMap { k -> ids.map { "${k}_$it" } }
        assertEquals(200_000, names.map(ChangeLog::nameOf).toSet().size)
    }

    // 3. A stop before and after every write.

    private fun fill(s: KeyValueStore, name: String, id: String) {
        val repo = ProgressRepository(s, now = { clock++ }, newId = { id })
        if (s.getString("students_v1") == null) repo.saveProfile(repo.current().id, name, "Grade 1", "", "") else repo.saveProfile(null, name, "Grade 1", "", "")
        repeat(2) { repo.record(Activity.LESSON, "letter:A", 2, 3, id) }; MasteryTracker(s) { clock }.apply(id, LessonOutcome("letter:A", listOf(true), 0, true))
        val spec = AssignmentSpec(title = "A-Z", input = "A-Z"); val line = listOf(listOf(SketchStroke(listOf(Pt(1f, 2f), Pt(3f, 4f)), 1L, 2f)))
        SavedWork(s) { clock++ }.savePaper(id, spec, line); SavedWork(s).list(id)
        ClassRepository(s, now = { clock++ }, newId = { "w${clock}" }).let { c -> c.submit(c.assign(spec, "", listOf(id), "")!!.id, id, emptyList()) }
    }
    private fun of(all: Map<String, Any>, id: String) = all.filter { (k, v) -> id in k || id in "$v" }

    /**
     * Stops the app before and after each write of [change], then also before and after each write of the recovery that follows, and starts it
     * three more times. Each time the phone holds everything from before or everything from after, and does not change its mind.
     */
    private fun stopEverywhere(name: String, make: () -> Pair<Phone, KeptStore>, wanted: Map<String, Any?>? = null, change: (KeptStore) -> Unit) {
        val (q, s) = make(); val before = s.all(); q.writes = 0; change(s); val after = s.all(); val writes = q.writes; var ends = 0
        // Who stops before the answer may also find the whole save that was about to be taken back.
        val all = wanted?.let { w -> (before + w.filterValues { it != null }.mapValues { it.value!! }) - w.filterValues { it == null }.keys }
        assertTrue(writes > 0)
        for (at in 1..writes) for (how in listOf(Write.STOPPED, Write.STOPPED_AFTER)) {
            fun stopped() = make().let { (p, store) -> p.writes = 0; p.stop = at to how; runCatching { change(store) }; p.stop = null; p }
            val one = stopped(); val end = one.restart().all(); val again = one.writes
            assertTrue("$name, write $at $how: neither before nor after", end == before || end == after || end == all); ends++
            for (r in 1..again) for (h in listOf(Write.STOPPED, Write.STOPPED_AFTER)) {
                val p = stopped(); p.files.forEach { it.startAgain() }; p.writes = 0; p.stop = r to h; assertTrue(runCatching { p.open() }.isFailure); p.stop = null
                repeat(3) { assertEquals("$name, write $at $how, then recovery write $r $h, start $it", end, p.restart().all()) }; ends++
                assertEquals("both files are the same", p.main.all(), (p.rest.all() + p.sent.all() + p.pages.all()) - "kept_twice_number")
            }
        }
        println("STOPS $name: $writes writes, $ends different ends")
    }
    private fun twoChildren(): Pair<Phone, KeptStore> { clock = 1_000L; val p = Phone(); val s = p.open(); fill(s, "Asha", "aaaaaaaa"); fill(s, "Ravi", "bbbbbbbb"); s.settle(); return p to s }

    @Test fun aStopAtAnyWriteOfASave() = stopEverywhere("save", ::twoChildren) { it.change(mapOf("records_v1" to "[]", "saved_work_v1_aaaaaaaa" to null, "class_submissions_v1" to "[]", "n" to 5)) }
    @Test fun aStopAtAnyWriteOfAConfirmedSave() = stopEverywhere("confirmed save", ::twoChildren) { it.change(mapOf("records_v1" to "[]", "saved_work_v1_aaaaaaaa" to null, "class_submissions_v1" to "[]", "n" to 5), wait = true) }

    @Test fun aStopAtAnyWriteOfDeletingAChild() = stopEverywhere("deleting a child", ::twoChildren) { assertEquals(Removal.DONE, ChildData(it, photos, removals).delete("aaaaaaaa")) }

    @Test fun aStopAtAnyWriteOfARestore() {
        val old = MemoryStore(); clock = 1L; fill(old, "Asha", "aaaaaaaa"); fill(old, "Meena", "cccccccc"); val backup = BackupContent(1L, old.m, null)
        stopEverywhere("restore", ::twoChildren) { assertTrue(it.change(Restore.plan(it.all(), null, backup)!!.changes, wait = true)) }
    }

    /** The original has no room, so the save is taken back, and the app stops during that. */
    @Test fun aStopAtAnyWriteOfTakingASaveBack() {
        val save = mapOf("records_v1" to "[]", "saved_work_v1_aaaaaaaa" to null, "class_submissions_v1" to "[]")
        for (later in listOf(false, true)) stopEverywhere("taking back${if (later) ", also refused" else ""}", {
            twoChildren().also { (p, _) -> var n = 0; p.full = { f -> f === p.main && (later || n++ == 0) } }
        }, save) { s -> assertFalse(s.change(save, wait = true)) }
    }

    @Test fun aDeletedChildStaysAwayAlsoFromAFullPhoneLater() {
        val (p, s) = twoChildren(); ChildData(s, photos, removals).delete("aaaaaaaa")
        p.full = { true }; s.putInt("n", 1); p.full = { false }
        repeat(3) { val all = p.restart().all(); assertTrue(of(all, "aaaaaaaa").isEmpty()); assertEquals(listOf("Ravi"), ProgressRepository(p.restart()).students().map { it.name }) }
        for (f in p.files) assertTrue(of(f.all(), "aaaaaaaa").isEmpty())
    }

    /** A child is deleted, brought back from a backup, practises, and is deleted again. */
    @Test fun deletedRestoredAndDeletedAgain() {
        val (p, s) = twoChildren(); val backup = BackupContent(1L, s.all(), null); val asha = of(s.all(), "aaaaaaaa").keys - "current_student"; val ravi = s.all().filterKeys { "bbbbbbbb" in it }
        ChildData(s, photos, removals).delete("aaaaaaaa"); var now = p.restart(); assertTrue(of(now.all(), "aaaaaaaa").isEmpty())
        assertTrue(now.change(Restore.plan(now.all(), null, backup)!!.changes, wait = true)); now = p.restart(); assertEquals(asha, of(now.all(), "aaaaaaaa").keys); assertEquals(2, ProgressRepository(now).records("aaaaaaaa").size)
        ProgressRepository(now).record(Activity.LESSON, "letter:B", 1, 1, "aaaaaaaa"); ChildData(now, photos, removals).delete("aaaaaaaa")
        now = p.restart(); assertTrue(of(now.all(), "aaaaaaaa").isEmpty()); assertEquals(ravi, now.all().filterKeys { "bbbbbbbb" in it }); assertNull(now.getString("mastery_v1_aaaaaaaa"))
    }
}
