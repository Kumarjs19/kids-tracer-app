package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.junit.Assert.*
import org.junit.Test
import java.io.File

private class Store : KeyValueStore {
    val m = HashMap<String, Any>()
    override fun getString(key: String) = m[key] as String?
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getInt(key: String, default: Int) = m[key] as Int? ?: default
    override fun putInt(key: String, value: Int) { m[key] = value }
    override fun getLong(key: String, default: Long) = m[key] as Long? ?: default
    override fun putLong(key: String, value: Long) { m[key] = value }
    override fun remove(key: String) { m.remove(key) }
}

class RewardsTest {
    private val day = MasteryTracker.DAY_MS
    private var clock = 100 * day + 3_600_000L
    private fun book(s: KeyValueStore = Store()) = RewardBook(s, { clock }, { 0L })
    private val content = Content.parse(
        listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map { File(it) }.first { it.exists() }.readText()
    )

    private fun rec(id: String, level: Mastery = Mastery.PRACTISING, seen: Long = 0, due: Long = 0) =
        ItemRecord(id, level, 0, 1, 1, 0, seen, due, 0, emptyMap())

    @Test fun aStickerIsEarnedOnceAndKept() {
        val b = book()
        assertTrue(b.lessonFinished("k", "letter:A").newSticker)
        assertFalse(b.lessonFinished("k", "letter:A").newSticker)
        assertEquals(setOf("letter:A"), b.stickers("k").keys)
        assertTrue(book().stickers("someone else").isEmpty())
    }

    @Test fun dailyGoalIsReachedExactlyOnceAndResetsTomorrowWithoutPenalty() {
        val s = Store(); val b = book(s)
        val r = (1..4).map { b.lessonFinished("k", "x$it") }
        assertEquals(listOf(false, false, true, false), r.map { it.goalReachedNow })
        assertEquals(4, b.doneToday("k")); assertEquals(1, b.daysPlayed("k"))
        clock += 5 * day                       // missed four days: nothing is lost
        assertEquals(0, b.doneToday("k")); assertEquals(1, b.daysPlayed("k"))
        assertTrue(b.lessonFinished("k", "x9").newDay)
        assertEquals(2, b.daysPlayed("k")); assertEquals(5, b.stickers("k").size)
    }

    @Test fun learnersKeepSeparateBooks() {
        val b = book(); b.lessonFinished("a", "letter:A")
        assertEquals(0, b.doneToday("b")); assertTrue(b.stickers("b").isEmpty())
    }

    @Test fun nextUpStartsAtTheFirstLetterThenFollowsTheJourneyLastUsed() {
        val first = NextUp.pick(content, emptyMap(), clock)!!
        assertEquals("letters_to_reading", first.journey.id); assertEquals("letter:A", first.item.id); assertFalse(first.revision)
        val nums = content.journey("numbers_to_maths")!!.items[0]
        val p = NextUp.pick(content, mapOf(nums.id to rec(nums.id, seen = 5)), clock)!!
        assertEquals("numbers_to_maths", p.journey.id); assertEquals("number:2", p.item.id)
    }

    @Test fun nextUpPutsSomethingToRememberFirstAndSkipsAnythingNotDueYet() {
        val a = "letter:A"; val b = "letter:B"
        val due = NextUp.pick(content, mapOf(a to rec(a, due = clock - 1), b to rec(b, due = clock + day)), clock)!!
        assertTrue(due.revision); assertEquals(a, due.item.id)
        assertFalse(NextUp.pick(content, mapOf(b to rec(b, due = clock + day)), clock)!!.revision)
    }

    @Test fun nextUpNeverRunsOutOfSomethingToDo() {
        val all = content.journeys.flatMap { j -> j.items.map { it.id to rec(it.id, if (it.id == "word:map") Mastery.INTRODUCED else Mastery.MASTERED) } }.toMap()
        assertEquals("word:map", NextUp.pick(content, all, clock)!!.item.id)
    }
}
