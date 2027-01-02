package com.example.kidstracer.features.backup

import com.example.kidstracer.features.accounts.ChildData
import com.example.kidstracer.features.accounts.Removal
import com.example.kidstracer.features.accounts.RemovalJob
import com.example.kidstracer.features.accounts.RemovalWords
import com.example.kidstracer.features.accounts.Removals
import com.example.kidstracer.features.learning.CraftPhotos
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Deleting a child on a phone that is full, or that stops in the middle. A photo may go only after the records are gone for good. */
class FullPhoneRemovalTest {
    private val top = java.nio.file.Files.createTempDirectory("removal").toFile()
    @After fun tidy() { top.deleteRecursively() }
    private val asha = "aaaaaaaa"; private val ravi = "bbbbbbbb"

    private inner class Phone(name: String, only: Boolean = false) {
        val folder = File(top, name); val photos = CraftPhotos(File(folder, "crafts")); val removals = Removals(File(folder, "removing")); val aside = SetAside(File(folder, "aside"))
        val main = FlakyStore(); val rest = FlakyStore(); val pages = FlakyStore(); val files = listOf(main, rest, pages)
        var writes = 0; var stop: Pair<Int, Write>? = null; var full: (FlakyStore) -> Boolean = { false }; var papers = 0
        var store: KeptStore
        init {
            files.forEach { f -> f.fate = { writes++; stop?.takeIf { it.first == writes }?.second ?: if (full(f)) Write.REFUSED else Write.DONE } }
            store = open(); var t = 1L
            for ((id, child) in listOfNotNull(asha to "Asha", if (only) null else ravi to "ರವಿ")) {
                val repo = ProgressRepository(store, now = { t++ }, newId = { id })
                if (id == asha) repo.saveProfile(repo.current().id, child, "Grade 1", "", "") else repo.saveProfile(null, child, "", "", "")
                repo.record(Activity.LESSON, "letter:A", 1, 1, id); store.putString("saved_work_v1_$id", "[]"); store.putString("mastery_v1_$id", "{}")
                photos.file(id, "puppet").apply { parentFile!!.mkdirs() }.writeText(child)
            }
            aside.keep("records_v1", "broken $asha", Repair.PART, 1L); aside.keep("records_v1", "broken $ravi", Repair.PART, 2L)
            store.settle(); writes = 0
        }
        private fun open() = KeptStore(main, SplitStore(rest, mapOf("saved_work_v1" to pages)), aside) { 9L }
        fun data() = ChildData(store, photos, removals) { papers++ }
        fun restart() { files.forEach { it.startAgain() }; stop = null; store = open() }
        fun here(id: String) = store.all().any { (k, v) -> id in k || id in "$v" }
        fun photo(id: String) = photos.file(id, "puppet").exists()
        /** As when the app starts: the unfinished deletions go on. */
        fun startApp() { restart(); data().finish() }
        fun allGone(at: String) {
            repeat(2) {
                assertFalse(at, here(asha)); assertFalse(at, photo(asha)); assertTrue(at, removals.all().isEmpty())
                files.forEach { f -> assertTrue(at, f.onDisk().none { (k, v) -> asha in k || asha in "$v" }) }
                assertTrue(at, aside.notes().none { asha in it.file.readText() })
                startApp()
            }
        }
        fun raviIsFine(at: String) { assertTrue(at, photo(ravi)); assertEquals(at, 1, ProgressRepository(store).records(ravi).size); assertTrue(at, ProgressRepository(store).students().any { it.name == "ರವಿ" }); assertTrue(at, aside.notes().any { ravi in it.file.readText() }) }
    }

    @Test fun aFullPhoneDeletesNothingSaysSoAndFinishesWhenThereIsRoom() {
        val ways = mapOf<String, (Phone) -> (FlakyStore) -> Boolean>("everything" to { _ -> { true } }, "main" to { p -> { it === p.main } }, "copy" to { p -> { it === p.rest } }, "pages" to { p -> { it === p.pages } })
        for ((name, way) in ways) for (again in listOf("button", "start")) {
            val at = "$name $again"; val p = Phone(at); val before = p.store.all(); p.full = way(p)
            repeat(2) { assertEquals(at, Removal.WAITING, p.data().delete(asha)) }
            assertEquals("$at: the whole child is still here", before, p.store.all()); assertTrue(at, p.photo(asha)); assertEquals(at, 0, p.papers)
            assertEquals("$at: nothing set aside is gone", 2, p.aside.notes().size)
            assertEquals(at, listOf(RemovalJob(asha, "Asha", false)), p.removals.all())
            // The phone is still full at the next starts.
            repeat(2) { p.startApp(); assertTrue(at, p.photo(asha) || !p.here(asha)); assertEquals(at, 1, p.removals.all().size) }
            p.full = { false }
            if (again == "start") p.startApp() else assertEquals(at, Removal.DONE, p.data().delete(asha))
            p.allGone(at); p.raviIsFine(at)
        }
    }

    /** Before and after every write, with room, and with a phone that is full from that write on. */
    @Test fun aStopAnywhereKeepsTheWholeChildOrFinishes() {
        val count = Phone("count").let { it.data().delete(asha); it.writes }; assertTrue(count > 0)
        for (only in listOf(false, true)) for (at in 1..count) for (how in listOf(Write.STOPPED, Write.STOPPED_AFTER)) for (later in listOf("room", "main full", "all full")) {
            val name = "$only $at $how $later"; val p = Phone(name, only); val before = p.store.all(); p.stop = at to how
            assertTrue(name, runCatching { p.data().delete(asha) }.isFailure); assertTrue("$name: no photo goes before the save is confirmed", p.photo(asha))
            p.restart(); assertTrue("$name: a part of a child", p.store.all() == before || !p.here(asha))
            p.full = { later == "all full" || (later == "main full" && it === p.main) }
            p.startApp()
            if (!p.photo(asha)) { p.restart(); assertFalse("$name: back without photos", p.here(asha)) }
            p.full = { false }; p.startApp(); p.allGone(name); if (!only) p.raviIsFine(name)
            if (only) assertEquals(name, listOf("Student 1"), ProgressRepository(p.store).students().map { it.name })
        }
    }

    /** The records are gone for good, and then the app stops before the photos. */
    @Test fun theNextStartDeletesPhotosThatWereLeft() {
        for (last in listOf(false, true)) {
            val p = Phone("left $last", only = last); p.data().delete(asha)
            p.removals.add(RemovalJob(asha, "Asha", last)); p.photos.file(asha, "puppet").apply { parentFile!!.mkdirs() }.writeText("photo"); p.aside.keep("records_v1", "Asha", Repair.PART, 3L)
            p.startApp(); p.allGone("left $last"); if (!last) p.raviIsFine("left")
        }
    }

    /** Gone in the copy but not in the original: the next start knows it only from the copy, so the photos wait. */
    @Test fun photosWaitUntilTheOriginalHasItToo() {
        val p = Phone("behind"); p.stop = 3 to Write.STOPPED; runCatching { p.data().delete(asha) }; p.full = { it === p.main }; p.restart()
        assertFalse(p.here(asha)); assertEquals(Removal.UNFINISHED, p.data().delete(asha)); assertTrue(p.photo(asha))
        p.full = { false }; assertEquals(Removal.DONE, p.data().delete(asha)); p.allGone("behind")
    }

    @Test fun withoutRoomForTheNoteNothingIsTried() {
        val p = Phone("no note"); File(p.folder, "removing").writeText("no folder can be made here"); val before = p.store.all()
        assertEquals(Removal.FAILED, p.data().delete(asha)); assertEquals(0, p.writes); assertEquals(before, p.store.all()); assertTrue(p.photo(asha))
    }

    @Test fun aGrownUpCanChangeTheirMind() {
        val p = Phone("kept"); p.full = { true }; p.data().delete(asha); p.removals.end(asha); p.full = { false }
        repeat(2) { p.startApp(); assertTrue(p.here(asha) && p.photo(asha)) }
    }

    @Test fun clearingTheHistoryIsAllOrNothing() {
        val p = Phone("history"); val before = p.store.all(); p.full = { true }
        assertFalse(p.data().clearHistory(asha)); assertEquals(before, p.store.all()); p.full = { false }; p.restart(); assertEquals(before, p.store.all())
        assertTrue(p.data().clearHistory(asha)); p.restart(); assertTrue(ProgressRepository(p.store).records(asha).isEmpty()); p.raviIsFine("history")
    }

    @Test fun theNoteKeepsNameAndId() {
        val r = Removals(File(top, "names")); val long = "ಅಆಇಈಉಊಋಎಏಐಒಓಔಕಖಗಘಙಚಛಜಝಞಟ"
        for (n in listOf("Asha", "ರವಿ", "a/b.c", long, "")) { assertTrue(r.add(RemovalJob("id1", n, true))); assertEquals(listOf(RemovalJob("id1", n, true)), r.all()) }
        File(top, "names/other").writeText(""); assertEquals(1, r.all().size); r.end("id1"); assertTrue(r.all().isEmpty())
    }

    @Test fun onlyAFinishedDeletionIsSilent() {
        for (r in Removal.values()) RemovalWords.text(r, "Asha").let { t -> if (r == Removal.DONE || r == Removal.NO_CHILD) assertNull(t) else assertTrue("Asha" in t!! && "storage may be full" in t) }
    }
}
