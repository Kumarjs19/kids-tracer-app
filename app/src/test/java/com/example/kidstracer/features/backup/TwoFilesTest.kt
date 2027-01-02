package com.example.kidstracer.features.backup

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** A preferences file as Android has it: a change is in memory at once and on the disk only when there is room. */
internal class DiskStore : WholeStore {
    private var disk = mapOf<String, Any>(); private var m = linkedMapOf<String, Any>()
    var full = false
    fun startAgain() { m = LinkedHashMap(disk) }
    override fun getString(key: String) = m[key] as String?
    override fun putString(key: String, value: String) { change(mapOf(key to value)) }
    override fun getInt(key: String, default: Int) = m[key] as Int? ?: default
    override fun putInt(key: String, value: Int) { change(mapOf(key to value)) }
    override fun getLong(key: String, default: Long) = m[key] as Long? ?: default
    override fun putLong(key: String, value: Long) { change(mapOf(key to value)) }
    override fun remove(key: String) { change(mapOf(key to null)) }
    override fun all() = m.toMap()
    override fun change(changes: Map<String, Any?>, wait: Boolean): Boolean {
        changes.forEach { (k, v) -> if (v == null) m.remove(k) else m[k] = v }
        if (!full) disk = m.toMap()
        // Without waiting nobody is told.
        return !wait || !full
    }
}

/** What the two files hold when the app stops, or the phone is full, between or in the middle of them. */
class TwoFilesTest {
    private val folder = java.nio.file.Files.createTempDirectory("two").toFile()
    @After fun tidy() { folder.deleteRecursively() }
    private val aside = SetAside(File(folder, "aside"))

    /** Any change, stopped at any of the three files: afterwards there is all of it or none of it, the same in both, and later damage brings nothing older back. */
    @Test fun aChangeIsThereAsAWholeOrNotAtAll() {
        for (seed in 1..300) {
            val rnd = Random(seed); val main = MemoryStore(); val rest = MemoryStore(); val pages = MemoryStore(); var clock = 0L
            fun start() = KeptStore(main, SplitStore(rest, mapOf("page" to pages)), aside) { clock++ }
            fun some() = (0..rnd.nextInt(4)).associate { listOf("a", "b", "n", "page_1", "page_2").random(rnd) to if (rnd.nextInt(3) == 0) null else "[${rnd.nextInt(1000)}]" }
            var store = start(); var now = emptyMap<String, Any>()
            repeat(25) { step ->
                val change = some(); val next = now.toMutableMap().apply { change.forEach { (k, v) -> if (v == null) remove(k) else put(k, v) } }
                val at = rnd.nextInt(6); val file = listOf(pages, rest, main).getOrNull(at)
                file?.stop = true
                val whole = runCatching { store.change(change) }.isSuccess
                file?.stop = false
                if (whole) now = next else {
                    store = start()
                    now = if (at == 2) next else now
                }
                assertEquals("seed $seed, step $step, stopped at $at", now, store.all())
                if (!whole) { assertEquals(main.m, rest.m + pages.m - "kept_twice_number"); val again = start(); assertEquals("a second start changes nothing", now, again.all()) }
                now.keys.randomOrNull(rnd)?.let { main.m[it] = "[{"; assertEquals("repaired", now[it], start().getString(it)); aside.forgetAll(); store = start() }
            }
        }
    }

    /** Android leaves out a write when the next one is already waiting, so the original can be several changes behind. */
    @Test fun severalChangesBehindAreAllFinished() {
        for (behind in listOf(1, 2, 10, 200)) {
            val main = MemoryStore(); val copy = MemoryStore(); val store = KeptStore(main, copy, aside)
            store.putString("a", "[1]"); store.putString("gone", "[1]"); val then = main.m.toMap()
            store.remove("gone"); repeat(behind - 1) { store.putInt("n", it) }; val end = store.all()
            main.m.clear(); main.m += then
            assertEquals("$behind behind", end, KeptStore(main, copy, aside).all()); assertEquals(main.m, copy.m)
        }
    }

    /** The other way round: the copy could not be written for a while. What is newer in the original is never replaced by it. */
    @Test fun aCopyThatFellBehindIsBroughtUpToDateAndNeverWins() {
        val main = DiskStore(); val copy = DiskStore(); val store = KeptStore(main, copy, aside)
        store.putString("list", "[1,2,3]"); store.putString("old", "[0]")
        copy.full = true; store.putString("list", "[2]"); store.remove("old"); copy.full = false; copy.startAgain(); main.startAgain()
        assertEquals("[1,2,3]", copy.getString("list"))
        val again = KeptStore(main, copy, aside)
        assertEquals("[2]", again.getString("list")); assertNull(again.getString("old")); assertEquals(main.all(), copy.all())
        main.putString("list", "[{"); assertEquals("the copy no longer has what was deleted", "[2]", KeptStore(main, copy, aside).getString("list"))
    }

    @Test fun whenEitherFileIsFullTheAnswerIsNoAndNothingHasChanged() {
        for (full in 0..2) {
            val main = DiskStore(); val rest = DiskStore(); val pages = DiskStore()
            fun start() = KeptStore(main, SplitStore(rest, mapOf("page" to pages)), aside)
            val store = start(); store.change(mapOf("a" to "[1]", "page_1" to "[1]", "n" to 7)); val before = store.all()
            val file = listOf(pages, rest, main)[full]; file.full = true
            assertFalse("$full", store.change(mapOf("a" to null, "page_1" to "[2]", "page_2" to "[3]", "n" to 8), wait = true))
            assertEquals(before, store.all()); assertEquals(main.all(), rest.all() + pages.all() - "kept_twice_number")
            file.full = false; listOf(main, rest, pages).forEach { it.startAgain() }
            assertEquals("after a new start, $full", before, start().all())
            assertTrue(start().change(mapOf("a" to "[2]"), wait = true)); listOf(main, rest, pages).forEach { it.startAgain() }; assertEquals("[2]", start().getString("a"))
        }
    }

    /** The file with the pages is lost and the original is one change behind: a page that is only missing was not deleted. */
    @Test fun aLostFileOfTheCopyDeletesNothing() {
        val main = MemoryStore(); val rest = MemoryStore(); val pages = MemoryStore()
        fun start() = KeptStore(main, SplitStore(rest, mapOf("page" to pages)), aside)
        val store = start(); store.putString("page_1", "[1]")
        main.stop = true; runCatching { store.putString("page_1", "[2]") }; main.stop = false; pages.m.clear()
        assertEquals("[1]", start().getString("page_1")); assertEquals("[1]", pages.m["page_1"])
    }

    @Test fun theLogHoldsNoNamesAndStaysSmall() {
        val main = MemoryStore(); val copy = MemoryStore(); val store = KeptStore(main, copy, aside)
        repeat(200) { store.putString("mastery_v1_abcdef12", "[$it]") }
        val log = main.m[KeptStore.LOG] as String
        assertFalse("abcdef12" in log); assertTrue(log.length < 1000); assertEquals(200L, ChangeLog.read(log).last)
        assertEquals(setOf("mastery_v1_abcdef12"), store.all().keys); assertFalse(BackupFile.travels(KeptStore.LOG))
        assertEquals(0L, ChangeLog.read("rubbish").last); assertEquals(0L, ChangeLog.read(null).last)
    }
}
