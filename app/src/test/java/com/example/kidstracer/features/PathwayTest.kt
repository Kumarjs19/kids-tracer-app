package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PathwayTest {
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

    private val content = Content.parse(
        listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map { File(it) }.first { it.exists() }.readText()
    )
    private val reading = content.paths.first { it.id == "reading" }
    private val maths = content.paths.first { it.id == "maths" }
    private fun rec(id: String, level: Mastery = Mastery.PRACTISING, seen: Long = 0, due: Long = 0, streak: Int = 1, wrong: Int = 0) =
        ItemRecord(id, level, streak, 5 + wrong, 5, 0, seen, due, 0, emptyMap())
    private fun records(vararg r: ItemRecord) = r.associateBy { it.itemId }

    /** Takes the check, knowing everything in the journeys before [knows]. */
    private fun take(path: LearningPath, knows: String?, seed: Long): Pair<String, Int> {
        var c = StartCheck(path, seed); var n = 0
        while (c.question(content) != null) { n++; c = c.answer(content, knows == null || path.journeys[c.stage] in path.journeys.takeWhile { it != knows }); assertTrue(n < 30) }
        assertTrue(c.done)
        return c.start(content) to n
    }

    @Test fun theCheckEndsAtTheFirstThingThatIsNotKnown() {
        for (seed in 1L..50L) {
            assertEquals("numbers_to_maths" to 1, take(maths, "numbers_to_maths", seed))
            for (j in maths.journeys.takeWhile { it != "same_groups" }) assertEquals("the signs cannot be checked alone, so nobody skips them", if (j == "number_patterns") "zero_and_signs" else j, take(maths, j, seed).first)
            assertEquals("tens and ones are not in the check, so nobody skips them", "tens_and_ones" to 12, take(maths, null, seed))
            assertEquals("letters_to_reading", take(reading, "letters_to_reading", seed).first)
            assertEquals("sounds cannot be checked without recordings, so they are not taken as known", "listening_games", take(reading, "blend_and_read", seed).first)
            assertEquals("who reads words does not go back to sounds", "first_sentences", take(reading, "first_sentences", seed).first)
            assertEquals("stories cannot be checked alone, so the longer words after them decide", "letter_teams", take(reading, null, seed).first)
            assertEquals("first_stories", take(reading, "more_words", seed).first)
        }
    }

    @Test fun oneMistakeIsNotAPassAndTheSameSeedAsksTheSame() {
        for (seed in 1L..50L) {
            val c = StartCheck(maths, seed)
            assertEquals(c.question(content), c.question(content))
            val second = c.answer(content, true)
            assertEquals(0, second.stage); assertNotEquals(c.question(content), second.question(content))
            assertEquals("numbers_to_maths", second.answer(content, false).start(content))
        }
    }

    @Test fun aStartingPlaceIsKeptPerChildAndIsNotMastery() {
        val s = Store(); val p = Placement(s)
        p.save("ann", "maths", "number_bonds"); p.save("ann", "reading", "letter_sounds")
        assertEquals(mapOf("maths" to "number_bonds", "reading" to "letter_sounds"), Placement(s).all("ann"))
        assertTrue(p.all("ben").isEmpty()); assertTrue(MasteryTracker(s).all("ann").isEmpty())
        p.forget("ann"); assertTrue(p.all("ann").isEmpty())
        s.putString("placement_v1_ann", "{{ broken"); assertTrue(p.all("ann").isEmpty())
    }

    @Test fun nextUpStartsWhereTheCheckPointed() {
        val first = NextUp.pick(content, emptyMap(), 10, mapOf("reading" to "blend_and_read"))!!
        assertEquals("word:cat", first.item.id); assertEquals("Your starting place.", first.why)
        val a = "letter:A"
        val on = NextUp.pick(content, records(rec(a, seen = 5)), 10, mapOf("reading" to "blend_and_read"))!!
        assertEquals("one old letter does not pull the child back", "blend_and_read", on.journey.id)
        val gone = NextUp.pick(content, emptyMap(), 10, mapOf("reading" to "no_such_journey"))!!
        assertEquals("letter:A", gone.item.id)
    }

    @Test fun readingAndMathsTakeTurns() {
        val l = listOf("letter:A", "letter:B", "letter:C").mapIndexed { n, id -> rec(id, seen = 10L + n) }
        assertEquals("letters_to_reading", NextUp.pick(content, records(l[0], l[1]), 99)!!.journey.id)
        val p = NextUp.pick(content, records(*l.toTypedArray()), 99)!!
        assertEquals("number:1", p.item.id); assertEquals("Let's do some maths now.", p.why)
        assertEquals("then maths goes on", "number:2", NextUp.pick(content, records(*l.toTypedArray(), rec("number:1", seen = 50)), 99)!!.item.id)
    }

    @Test fun somethingTrickyGetsHelpFirstAndThenComesBack() {
        val cat = rec("word:cat", seen = 50, due = 60, streak = 0, wrong = 3)
        val p = NextUp.pick(content, records(cat, rec("sound:c", Mastery.MASTERED, 5)), 99)!!
        assertTrue(p.item.id, p.item.id in setOf("sound:a", "sound:t")); assertEquals("cat is tricky. This will help.", p.why); assertFalse(p.revision)
        val back = NextUp.pick(content, records(cat, rec(p.item.id, seen = 70, due = 500)), 99)!!
        assertEquals("word:cat", back.item.id); assertTrue(back.revision)
        // An easier group of sums, or for the first group the journey before it.
        assertEquals("sums:add-10", NextUp.pick(content, records(rec("sums:take-10", seen = 50, due = 60, streak = 0, wrong = 4)), 99)!!.item.id)
        assertEquals("number_bonds", NextUp.pick(content, records(rec("sums:add-5", seen = 50, due = 60, streak = 0, wrong = 4)), 99)!!.journey.id)
        assertEquals("blend_and_read", NextUp.pick(content, records(rec("sentence:cat-on-bed", seen = 50, due = 60, streak = 0, wrong = 4)), 99)!!.journey.id)
        assertEquals("one slip is not a difficulty", "word:cat", NextUp.pick(content, records(cat.copy(attempts = 6)), 99)!!.item.id)
        assertEquals("a letter has nothing easier", "letter:B", NextUp.pick(content, records(rec("letter:B", seen = 50, due = 60, streak = 0, wrong = 4)), 99)!!.item.id)
    }

    @Test fun everyJourneyIsOnOnePath() {
        assertTrue(content.copy(paths = content.paths.take(1)).problems().any { "one path" in it })
        assertTrue(content.copy(paths = content.paths + content.paths.take(1)).problems().any { "one path" in it })
    }

    @Test fun aloneAndWithAHintAreCountedApart() {
        val s = Store(); val item = "sums:add-5"
        val steps = listOf(StepKind.MEET, StepKind.SHOW, StepKind.SUM, StepKind.MISSING)
        val a = LessonAttempts(s, { 1L }, { "x" }).open("kid", item, false, steps)
            .answer(StepKind.SHOW, Skill.MATHS_PICTURES, true).hint(StepKind.SUM)
            .answer(StepKind.SUM, Skill.CALCULATING, true).answer(StepKind.MISSING, Skill.CALCULATING, false)
        LessonRecorder(s) { 5L }.finish("kid", a)
        val sum = LessonSummary.of(content, MasteryTracker(s).all("kid"), 5L)
        assertEquals("1 with a hint, 1 not yet", sum.skills.first { it.skill == Skill.CALCULATING }.how)
        assertEquals("1 alone", sum.skills.first { it.skill == Skill.MATHS_PICTURES }.how)
    }
}
