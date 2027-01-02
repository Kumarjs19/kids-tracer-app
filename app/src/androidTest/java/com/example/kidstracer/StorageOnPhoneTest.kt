package com.example.kidstracer

import android.content.Context
import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kidstracer.features.accounts.ChildData
import com.example.kidstracer.features.accounts.Removal
import com.example.kidstracer.features.accounts.Removals
import com.example.kidstracer.features.backup.KeptStore
import com.example.kidstracer.features.backup.PrefsFile
import com.example.kidstracer.features.backup.SetAside
import com.example.kidstracer.features.backup.SplitStore
import com.example.kidstracer.features.backup.WholeStore
import com.example.kidstracer.features.learning.CraftPhotos
import com.example.kidstracer.features.progress.ProgressRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.concurrent.thread
import kotlin.random.Random

/** [KeptStore] on Android's own preference files, which the unit tests only imitate. It uses files of its own, not the app's. */
@RunWith(AndroidJUnit4::class)
class StorageOnPhoneTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.applicationInfo.dataDir, "shared_prefs")
    private val told = File(context.noBackupFilesDir, "storage_test_aside")
    private val role = InstrumentationRegistry.getArguments().getString("role")
    private var turn = 0
    private val removing = File(context.noBackupFilesDir, "storage_test_removing")
    private val crafts = File(context.noBackupFilesDir, "storage_test_crafts")

    /** Android remembers a preferences file for as long as the process lives, also a deleted one. So every test has files with new names. */
    @Before fun start() { if (role == null) { clean(); turn = used; used += 1_000 } }
    @After fun stop() { if (role == null) clean() }
    private fun clean() {
        folder.setWritable(true); told.deleteRecursively(); confirmed.delete()
        folder.listFiles().orEmpty().filter { it.name.startsWith("storage_test") }.forEach { it.delete() }
        removing.deleteRecursively(); crafts.deleteRecursively()
    }
    private companion object { var used = 1_000 }

    /** One file whose next write can be the last thing that the app does. */
    private inner class Stopping(private val p: PrefsFile) : WholeStore by p {
        override fun change(changes: Map<String, Any?>, wait: Boolean): Boolean {
            check(--left != 0) { "stopped before" }
            return p.change(changes, wait).also { if (after) check(left != 1) { "stopped after" } }
        }
        // Delegation would go past the count.
        override fun undo(old: Map<String, Any?>) { change(old, true) }
        override fun mend(changes: Map<String, Any?>) = change(changes, true)
    }
    private var left = -1; private var after = false
    private fun name(part: String, t: Int = turn) = "storage_test_${t}_$part"
    private fun open() = KeptStore(Stopping(PrefsFile(context, name("main"))), SplitStore(Stopping(PrefsFile(context, name("rest"))), mapOf("page" to Stopping(PrefsFile(context, name("pages"))))), SetAside(told))

    /** Android keeps an open file in memory. A copy under a new name is read from the disk, as after a new start of the app. */
    private fun restart(): KeptStore {
        for (part in listOf("main", "rest", "pages")) {
            PrefsFile(context, name(part)).change(mapOf("flush" to null), wait = true) // waits for the writes that are on their way
            File(folder, name(part) + ".xml").takeIf { it.exists() }?.copyTo(File(folder, name(part, turn + 1) + ".xml"), overwrite = true)
        }
        turn++; left = -1; after = false
        return open()
    }
    private val first = mapOf<String, Any>("a" to "[1]", "kannada" to "ರವಿ \"<&>\" \n\uD83C\uDF31", "n" to 7, "long" to 5L, "page_1" to "[1]", "page_2" to "[2]")
    private val change = mapOf("a" to "[2]", "kannada" to null, "n" to 8, "page_1" to "[9]", "page_2" to null, "new" to "[3]")
    private val second = mapOf<String, Any>("a" to "[2]", "n" to 8, "long" to 5L, "page_1" to "[9]", "new" to "[3]")

    @Test fun savedValuesAreTheSameAfterANewStart() {
        open().change(first, wait = true); assertEquals(first, restart().all())
        restart().change(change); assertEquals(second, restart().all()); assertEquals(second, restart().all()); assertTrue(SetAside(told).notes().isEmpty())
    }

    @Test fun aStopBeforeOrAfterAnyFileLeavesAWholeState() {
        for (wait in listOf(false, true)) for (at in 1..3) for (late in listOf(false, true)) {
            turn += 10; open().change(first, wait = true); val store = restart()
            left = at + if (late) 1 else 0; after = late
            runCatching { store.change(change, wait) }
            val done = restart().all()
            assertTrue("$wait $at $late: $done", done == first || done == second); assertEquals(done, restart().all())
            // The copy has the change as soon as its second file is written.
            assertEquals("$wait $at $late", if (at == 3 || (at == 2 && late)) second else first, done)
        }
    }

    /** The folder cannot be written, which is what Android meets when the phone is full. */
    @Test fun aPhoneThatRefusesEveryWriteSaysNoAndKeepsWhatItHas() {
        open().change(first, wait = true); val store = restart()
        try {
            assertTrue("this test needs a folder that can be closed", folder.setWritable(false) && !folder.canWrite())
            assertFalse(store.change(change, wait = true)); assertEquals(first, store.all()); assertFalse(store.settle())
            store.putInt("later", 1)
        } finally { folder.setWritable(true) }
        assertEquals(1, store.getInt("later", 0)); assertTrue("with room again everything is written", store.settle())
        assertEquals(first + ("later" to 1), restart().all())
    }

    /** A child is deleted while nothing can be saved, then a photo cannot be deleted, and then the app starts again with room. */
    @Test fun aChildStaysWholeUntilThePhoneCanSaveTheDeletion() {
        val removals = Removals(removing); val photos = CraftPhotos(crafts)
        var store = open(); val repo = ProgressRepository(store); val id = repo.saveProfile(repo.current().id, "ರವಿ", "", "", "").let { repo.current().id }; store.putString("mastery_v1_$id", "{}")
        val photo = photos.file(id, "puppet").apply { parentFile!!.mkdirs(); writeText("photo") }
        store.settle(); store = restart(); val before = store.all()
        try {
            assertTrue(folder.setWritable(false) && !folder.canWrite())
            assertEquals(Removal.WAITING, ChildData(store, photos, removals).delete(id))
            assertEquals(before, store.all()); assertTrue(photo.exists()); assertEquals("ರವಿ", removals.all().single().name)
        } finally { folder.setWritable(true) }
        store = restart(); assertEquals("the deletion did not reach the phone", before, store.all())
        try {
            assertTrue(photo.parentFile!!.setWritable(false)); assertEquals(Removal.UNFINISHED, ChildData(store, photos, removals).delete(id)); assertTrue(photo.exists())
        } finally { photo.parentFile!!.setWritable(true) }
        store = restart(); assertTrue(ProgressRepository(store).students().none { it.id == id }); ChildData(store, photos, removals).finish()
        assertFalse(photo.exists()); assertTrue(removals.all().isEmpty()); assertTrue(restart().all().none { (k, v) -> id in k || id in "$v" })
    }

    @Test fun manyValuesAreSavedAndReadInReasonableTime() {
        val t = System.currentTimeMillis(); val store = open()
        repeat(1_000) { store.putString("v_$it", "[$it]") }; val saved = System.currentTimeMillis() - t
        val log = PrefsFile(context, name("main")).getString(KeptStore.LOG)!!.length
        val u = System.currentTimeMillis(); val again = restart(); assertEquals(1_000, again.all().size); val read = System.currentTimeMillis() - u
        println("1000 values: saved in $saved ms, read after a new start in $read ms, log $log bytes"); assertTrue("$log", log < 24 * (KeptStore.MOST + 1))
    }

    private val confirmed = File(context.noBackupFilesDir, "storage_test_confirmed")

    /**
     * Started by tools/kill_test.sh in two turns: with role=write the process saves without a pause and kills itself in the middle, and with
     * role=check a new process looks at what is there. Started without a role, as one of all tests, it only checks that saving and looking work.
     */
    @Test fun aKilledAppFindsOneWholeState() {
        fun saveOn(until: () -> Boolean) {
            val store = open(); var n = store.getInt("n", 0)
            while (!until()) {
                n++; val odd = n % 2 == 1
                val sure = n % 5 == 0
                val ok = store.change(mapOf("n" to n, "a" to "[$n]", "page_1" to "[$n,\"${"x".repeat(n % 7 * 3_000)}\"]", "odd" to if (odd) "[$n]" else null, "page_odd" to if (odd) "[$n]" else null, "other_${n % 40}" to n), wait = sure)
                if (sure && ok) confirmed.outputStream().use { it.write("$n".toByteArray()); it.fd.sync() }
            }
        }
        fun look(): Int {
            val all = open().all(); val n = all["n"] as Int? ?: 0; if (n == 0) return 0
            val odd = if (n % 2 == 1) "[$n]" else null
            assertEquals("[$n]", all["a"]); assertTrue((all["page_1"] as String).startsWith("[$n,")); assertEquals(odd, all["odd"]); assertEquals(odd, all["page_odd"]); assertEquals(n, all["other_${n % 40}"])
            val sure = confirmed.takeIf { it.exists() }?.readText()?.toIntOrNull() ?: 0; assertTrue("$n is older than $sure, which was confirmed", n >= sure)
            return n
        }
        when (role) {
            "write" -> { look(); thread { Thread.sleep(Random.nextLong(50, 1_500)); Process.killProcess(Process.myPid()) }; saveOn { false } }
            "check" -> println("KILL-TEST found ${look()}, confirmed ${confirmed.takeIf { it.exists() }?.readText()}")
            else -> { var n = 0; saveOn { n++ > 30 }; assertEquals(31, look()) }
        }
    }
}
