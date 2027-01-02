package com.example.kidstracer.features.backup

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** How one write to a file ends. */
internal enum class Write { DONE, /** The phone has no room: the change is in memory only. */ REFUSED, /** The app ends before the write. */ STOPPED, /** The app ends right after it. */ STOPPED_AFTER }

/** A preferences file as Android has it: a write puts the whole memory on the disk, or leaves the disk as it was. */
internal class FlakyStore : WholeStore {
    private var disk = mapOf<String, Any>(); private var m = linkedMapOf<String, Any>()
    var fate: () -> Write = { Write.DONE }
    var written = 0
    /** Android 7 does not write a change that changes nothing and says yes, also when the write before it was refused. */
    var android7 = false
    /** The values that are really on the phone. */
    fun onDisk() = disk.filterKeys { !it.startsWith("kept_twice") }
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
        val f = fate(); check(f != Write.STOPPED) { "the app stopped" }
        if (android7 && changes.all { (k, v) -> m[k] == v }) return true
        changes.forEach { (k, v) -> if (v == null) m.remove(k) else m[k] = v }
        if (f != Write.REFUSED) { disk = m.toMap(); written++ }
        check(f != Write.STOPPED_AFTER) { "the app stopped" }
        // Without waiting nobody is told.
        return !wait || f == Write.DONE
    }
}

/** The three questions of the review of 1 January 2027: recovery that fails, a copy far behind, and a save that reaches only some files. */
class RecoveryTest {
    private val folder = java.nio.file.Files.createTempDirectory("recovery").toFile()
    @After fun tidy() { folder.deleteRecursively() }
    private val aside = SetAside(File(folder, "aside")); private var clock = 0L
    private var main = FlakyStore(); private var rest = FlakyStore(); private var pages = FlakyStore()
    private var most = KeptStore.MOST; private var nameOf: (String) -> String = { ChangeLog.nameOf(it) }
    private fun open() = KeptStore(main, SplitStore(rest, mapOf("page" to pages)), aside, most, nameOf) { clock++ }
    /** The app is started anew and finds only what is on the disk. */
    private fun restart(): KeptStore { listOf(main, rest, pages).forEach { it.startAgain() }; return open() }
    private fun fates(m: Write = Write.DONE, r: Write = Write.DONE, p: Write = Write.DONE) { main.fate = { m }; rest.fate = { r }; pages.fate = { p } }

    // 1. A write fails while the store is being put right.

    @Test fun recoveryIsDoneAgainWhenTheOriginalCouldNotBeWritten() {
        val store = open(); store.change(mapOf("a" to "[1]", "gone" to "[1]"))
        fates(m = Write.REFUSED); store.change(mapOf("a" to "[2]", "gone" to null))
        repeat(3) { val s = restart(); assertEquals("start $it", mapOf<String, Any>("a" to "[2]"), s.all()) }
        fates(); assertEquals(mapOf<String, Any>("a" to "[2]"), restart().all()); assertEquals("[2]", main.getString("a")); assertNull(main.getString("gone"))
    }

    /** From the version before the changes had numbers: a value that only the copy has. */
    @Test fun aValueThatOnlyTheCopyHasIsNotDeletedAfterAFailedRecovery() {
        main.change(mapOf("kept_twice" to 1, "a" to "[1]")); rest.change(mapOf("kept_twice" to 1, "a" to "[1]", "only" to "[7]"))
        fates(m = Write.REFUSED); val store = open(); assertEquals("[7]", store.getString("only"))
        store.putString("a", "[2]"); fates()
        assertEquals(mapOf<String, Any>("a" to "[2]", "only" to "[7]"), restart().all())
    }

    @Test fun whatNeverHappenedStaysAwayWhenTheCopyCouldNotBePutRight() {
        val store = open(); store.change(mapOf("a" to "[1]", "page_1" to "[1]"))
        fates(r = Write.STOPPED); runCatching { store.change(mapOf("a" to "[2]", "page_1" to "[2]")) }
        fates(p = Write.REFUSED); val second = restart(); assertEquals("[1]", second.getString("page_1"))
        fates(p = Write.REFUSED, m = Write.REFUSED); second.change(mapOf("a" to "[3]", "page_1" to "[3]"))
        fates(); assertEquals("not a = 3 with page = 2", mapOf<String, Any>("a" to "[1]", "page_1" to "[1]"), restart().all())
    }

    // 2. More than 30 changes behind.

    @Test fun manyChangesBehindNothingIsLostAndNothingComesBack() {
        for (behind in listOf(29, 30, 31, 32, 100, 1000)) {
            main = FlakyStore(); rest = FlakyStore(); pages = FlakyStore()
            val store = open(); store.change(mapOf("deleted" to "[1]", "page_1" to "[1]", "newer" to "[1]", "page_2" to "[1]"))
            fates(m = Write.REFUSED); store.change(mapOf("deleted" to null, "page_1" to null, "newer" to "[2]", "page_2" to "[2]"))
            repeat(behind - 1) { store.putInt("n", it) }
            fates(); assertEquals("$behind behind", mapOf<String, Any>("newer" to "[2]", "page_2" to "[2]", "n" to behind - 2), restart().all())
        }
    }

    @Test fun manyChangesOverSeveralStartsWithoutRoom() {
        val store = open(); store.putString("deleted", "[1]"); fates(m = Write.REFUSED); store.remove("deleted")
        repeat(8) { start -> val s = restart(); repeat(9) { s.putInt("n$start", it) } }
        fates(); assertEquals((0..7).associate { "n$it" to 8 as Any }, restart().all())
    }

    @Test fun aCopyThatIsFarBehindNeverWins() {
        val store = open(); store.change(mapOf("deleted" to "[1]", "a" to "[1]", "page_1" to "[1]"))
        fates(r = Write.REFUSED, p = Write.REFUSED); store.change(mapOf("deleted" to null, "a" to "[2]", "page_1" to null)); repeat(50) { store.putInt("n", it) }
        fates(); assertEquals(mapOf<String, Any>("a" to "[2]", "n" to 49), restart().all())
    }

    // 3. A save, or taking one back, that reaches only some of the files.

    @Test fun aSaveWhosePagesWereRefusedIsNotFinishedHalf() {
        val store = open(); store.change(mapOf("a" to "[1]", "page_1" to "[1]"))
        fates(m = Write.REFUSED, p = Write.REFUSED); store.change(mapOf("a" to "[2]", "page_1" to "[2]"))
        fates(); assertEquals(mapOf<String, Any>("a" to "[1]", "page_1" to "[1]"), restart().all())
        assertTrue("a grown-up is told, and the rest is put aside", aside.notes().single().file.readText().contains("[2]"))
        assertTrue(RepairWords.of(aside.notes().single()).startsWith("The phone could not finish the latest saves."))
        assertEquals("told once", 1, restart().let { aside.notes().size })
    }

    @Test fun takingBackASaveReachesEveryFileThatStillWorks() {
        val store = open(); store.change(mapOf("a" to "[1]", "page_1" to "[1]"))
        // The original has no room, and then the pages have none for taking it back.
        var n = 0; main.fate = { Write.REFUSED }; pages.fate = { if (n++ == 0) Write.DONE else Write.REFUSED }
        assertFalse(store.change(mapOf("a" to "[2]", "page_1" to "[2]"), wait = true))
        assertEquals("[1]", store.getString("a")); assertEquals("[1]", rest.getString("a")); assertEquals("[1]", pages.getString("page_1"))
        fates(); assertEquals(mapOf<String, Any>("a" to "[1]", "page_1" to "[1]"), restart().all())
    }

    /**
     * Any mixture of the three, also while the store is put right. After each start there is exactly what there was after one of the changes,
     * never older than the last one that the original has on the disk, and never older than the last one that was answered with yes.
     */
    @Test fun afterAnyFailureThereIsOneWholeState() {
        var starts = 0; var refused = 0
        val runs = System.getenv("RECOVERY_RUNS")?.toIntOrNull() ?: 3_000; var stops = 0; var saves = 0; var told = 0
        for (seed in 1..runs) {
            val rnd = Random(seed); main = FlakyStore(); rest = FlakyStore(); pages = FlakyStore(); aside.forgetAll()
            val bad = listOf(0.05, 0.2, 0.5).random(rnd); val stop = listOf(0.0, 0.03, 0.15).random(rnd)
            fun fate() = rnd.nextDouble().let { if (it < stop) { stops++; if (it < stop / 2) Write.STOPPED else Write.STOPPED_AFTER } else if (it < stop + bad) Write.REFUSED.also { refused++ } else Write.DONE }
            // Some phones with a tiny log, and some where many names have the same short number.
            most = listOf(1, 3, 200).random(rnd); val few = listOf(0, 0, 2, 4).random(rnd); nameOf = { if (few == 0) ChangeLog.nameOf(it) else "${it.hashCode().mod(few)}" }
            val seven = rnd.nextBoolean(); listOf(main, rest, pages).forEach { it.android7 = seven }
            var store = open(); listOf(main, rest, pages).forEach { it.fate = ::fate }
            var possible = listOf(emptyMap<String, Any>())
            fun again() {
                fun start() { while (true) { starts++; store = runCatching { restart() }.getOrNull() ?: continue; break } }
                val written = main.written; start()
                val now = store.all(); assertTrue("seed $seed: $now is none of $possible", now in possible)
                start(); assertEquals("seed $seed: starting again changes nothing", now, store.all())
                possible = if (main.written > written) listOf(now) else possible + listOf(now)
            }
            repeat(60) {
                val before = store.all(); val change = (0..rnd.nextInt(3)).associate { listOf("a", "b", "c", "page_1", "page_2").random(rnd) to if (rnd.nextInt(3) == 0) null else "[${rnd.nextInt(100000)}]" }
                val next = before.toMutableMap().apply { change.forEach { (k, v) -> if (v == null) remove(k) else put(k, v) } }
                saves++; val wait = rnd.nextInt(3) == 0; val written = main.written
                val answer = runCatching { store.change(change, wait) }.getOrNull()
                if (answer == null) { possible = if (main.written > written) listOf(before, next) else possible + listOf(before, next); again(); return@repeat }
                assertEquals("seed $seed", if (answer) next else before, store.all())
                possible = if (main.written > written) listOf(store.all()) else possible + listOf(next)
                if (rnd.nextInt(8) == 0 && runCatching { store.settle() }.getOrElse { again(); false }) { assertEquals("seed $seed", store.all(), main.onDisk()); possible = listOf(store.all()) }
                if (rnd.nextInt(6) == 0) again()
            }
            told += aside.notes().size
        }
        println("HISTORIES $runs: $saves saves, $refused refused writes, $stops stops, $starts starts of the app, $told times something was put aside and told, 0 broken states")
        assertTrue("$starts starts, $refused refused writes", starts > 10000 && refused > 10000)
    }
}
