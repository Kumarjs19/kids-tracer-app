package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.features.mathteacher.data.HeldChanges
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.ProgressRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private class AttemptStore : KeyValueStore {
    val m = mutableMapOf<String, Any>()
    override fun getString(key: String) = m[key] as String?
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getInt(key: String, default: Int) = (m[key] as Int?) ?: default
    override fun putInt(key: String, value: Int) { m[key] = value }
    override fun getLong(key: String, default: Long) = (m[key] as Long?) ?: default
    override fun putLong(key: String, value: Long) { m[key] = value }
    override fun remove(key: String) { m.remove(key) }
    var stopBeforeSaving = false
    override fun <T> together(block: (KeyValueStore) -> T): T {
        val held = HeldChanges(this)
        val result = block(held)
        if (stopBeforeSaving) throw IllegalStateException("the app was closed")
        held.changes.forEach { (k, v) -> if (v == null) m.remove(k) else m[k] = v }
        return result
    }
}

class LessonAttemptTest {
    private val content = Content.parse(
        listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map(::File).first { it.exists() }.readText()
    )
    private val store = AttemptStore()
    private var t = 1_000_000L
    private val kid = "kid"
    private fun attempts() = LessonAttempts(store, { t })
    private fun tracker() = MasteryTracker(store) { t }
    private val history get() = ProgressRepository(store).records(kid)
    private fun finish(a: LessonAttempt) = LessonRecorder(store) { t }.finish(kid, a)

    private fun item(journey: String, symbol: String) = content.journey(journey)!!.items.first { it.symbol == symbol }
    private fun steps(journey: String, symbol: String) = QuestionFactory.lessonSteps(content.journey(journey)!!, item(journey, symbol))

    /** Plays a lesson to the end. [wrong] are answered wrongly first, [heard] says whether recordings were played. */
    private fun play(journey: String, symbol: String, heard: Boolean, wrong: Set<StepKind> = emptySet()): LessonRecorder.Finished {
        val i = item(journey, symbol)
        var a = attempts().open(kid, i.id, false, steps(journey, symbol))
        while (a.kind != null) {
            val k = a.kind!!
            a = if (k == StepKind.MEET) a else if (k == StepKind.TRACE) a.copy(traced = true) else a.answer(k, Skill.of(k, i, heard), k !in wrong)
            a = a.next(); attempts().save(kid, a)
        }
        return finish(a)
    }

    @Test fun closingTheAppKeepsStepAnswersHintsAndQuestions() {
        val s = steps("blend_and_read", "cat")
        var a = attempts().open(kid, "word:cat", false, s)
        a = a.next().hint(StepKind.BLEND).answer(StepKind.BLEND, Skill.READING, false); attempts().save(kid, a)
        val back = attempts().open(kid, "word:cat", false, s)
        assertEquals(a.copy(updatedMs = back.updatedMs), back)
        assertEquals(StepKind.BLEND, back.kind); assertEquals(setOf(StepKind.BLEND), back.hinted)
        val again = back.answer(StepKind.BLEND, Skill.READING, true)
        assertEquals("a second go cannot hide the first mistake", listOf(false), again.answers.map { it.correct })
    }

    @Test fun anOldOrDifferentLessonStartsAgain() {
        val s = steps("letters_to_reading", "A")
        val a = attempts().open(kid, "letter:A", false, s)
        assertNotEquals("another item", a.id, attempts().open(kid, "letter:B", false, s).id)
        val b = attempts().open(kid, "letter:A", false, s)
        assertNotEquals("revision", b.id, attempts().open(kid, "letter:A", true, s).id)
        val c = attempts().open(kid, "letter:A", false, s)
        t += MasteryTracker.SITTING_MS
        assertNotEquals("hours later", c.id, attempts().open(kid, "letter:A", false, s).id)
        assertEquals("unless it is still on the screen", attempts().all(kid).first().id, attempts().all(kid).first().let { t += MasteryTracker.DAY_MS; attempts().open(kid, "letter:A", false, s, it.id).id })
        assertTrue("another child", attempts().all("other").isEmpty())
        store.putString("attempts_v2_kid", "{broken"); assertTrue(attempts().all(kid).isEmpty())
    }

    @Test fun aFinishedLessonIsCountedOnce() {
        val f = play("letters_to_reading", "A", heard = false)
        assertNotNull(f.earned)
        val before = store.m.toMap()
        // The app was closed on the "lesson done" screen and opened again.
        val back = attempts().open(kid, "letter:A", false, steps("letters_to_reading", "A"), f.attempt.id)
        assertTrue(back.done)
        val again = finish(back)
        assertNull("no second celebration", again.earned); assertEquals(f.record, again.record)
        assertEquals(before, store.m.toMap()); assertEquals(1, history.size)
        assertNotEquals("choosing it again is a new lesson", f.attempt.id, attempts().open(kid, "letter:A", false, steps("letters_to_reading", "A")).id)
    }

    @Test fun stoppingWhileALessonIsCountedLeavesItWholeOrNotCounted() {
        val s = steps("letters_to_reading", "A")
        val a = s.fold(attempts().open(kid, "letter:A", false, s)) { x, k -> x.answer(k, Skill.LETTERS, true).next() }
        attempts().save(kid, a)
        val before = store.m.toMap()
        store.stopBeforeSaving = true
        assertTrue(runCatching { finish(a) }.isFailure)
        assertEquals("nothing half counted", before, store.m.toMap())
        store.stopBeforeSaving = false
        val back = attempts().open(kid, "letter:A", false, s, a.id)
        assertFalse(back.done); assertNotNull(finish(back).earned)
        assertEquals(1, history.size); assertEquals(1, RewardBook(store, { t }).doneToday(kid)); assertEquals(1, tracker().record(kid, "letter:A")!!.streak)
    }

    @Test fun openingAnotherLessonDoesNotWipeAMistake() {
        val s = steps("letters_to_reading", "A")
        attempts().save(kid, attempts().open(kid, "letter:A", false, s).answer(StepKind.FIND, Skill.LETTERS, false))
        attempts().open(kid, "letter:B", false, s)
        assertEquals(listOf(false), attempts().open(kid, "letter:A", false, s).answers.map { it.correct })
        ('C'..'Z').forEach { attempts().open(kid, "letter:$it", false, s) }
        assertEquals("only a few are kept", 5, attempts().all(kid).size)
    }

    @Test fun aLessonWithNoAnswersChangesNothing() {
        repeat(3) { play("letters_to_reading", "A", heard = false); t += MasteryTracker.DAY_MS }
        val known = tracker().record(kid, "letter:A")!!
        assertEquals(Mastery.MASTERED, known.level)
        val f = finish(attempts().open(kid, "letter:A", true, listOf(StepKind.FIND)))
        assertEquals(known, f.record); assertEquals(known, tracker().record(kid, "letter:A")); assertNull(f.earned); assertEquals(3, history.size)
        finish(attempts().open(kid, "letter:B", false, listOf(StepKind.FIND)))
        assertNull(tracker().record(kid, "letter:B"))
    }

    @Test fun wholeWordLessonsGiveNoSoundCredit() {
        repeat(5) {
            play("letter_sounds", "b", heard = false); play("blend_and_read", "cat", heard = false); t += MasteryTracker.DAY_MS
        }
        val b = tracker().record(kid, "sound:b")!!; val cat = tracker().record(kid, "word:cat")!!
        assertNull(b.skills[Skill.SOUNDS]); assertEquals(Mastery.MASTERED, b.skills.getValue(Skill.LETTERS).level)
        assertNull(cat.skills[Skill.BLENDING]); assertTrue(cat.skills.getValue(Skill.READING).level >= Mastery.MASTERED)
        assertEquals("not mastered without the sound", Mastery.DEVELOPING, b.level); assertEquals(Mastery.DEVELOPING, cat.level)
        assertTrue("and not asked every single day", b.dueMs > t + MasteryTracker.DAY_MS)
        repeat(3) { play("letter_sounds", "b", heard = true); t += MasteryTracker.DAY_MS }
        assertEquals(Mastery.MASTERED, tracker().record(kid, "sound:b")!!.skills.getValue(Skill.SOUNDS).level)
        assertEquals(Mastery.MASTERED, tracker().record(kid, "sound:b")!!.level)
    }

    @Test fun picturesAndBlendingAreSeparateResults() {
        repeat(3) { play("blend_and_read", "cat", heard = true, wrong = setOf(StepKind.BLEND)); t += MasteryTracker.DAY_MS }
        val r = tracker().record(kid, "word:cat")!!
        assertEquals(Mastery.MASTERED, r.skills.getValue(Skill.READING).level)
        assertEquals(SkillRecord(3, 0, 0, 0L, Mastery.PRACTISING), r.skills.getValue(Skill.BLENDING))
        val sum = LessonSummary.of(content, tracker().all(kid), t).skills.associateBy { it.skill }
        assertEquals(1, sum.getValue(Skill.READING).known); assertEquals(0, sum.getValue(Skill.BLENDING).known)
        assertFalse(Skill.SOUNDS in sum)
    }

    @Test fun aHintIsNotIndependentAndRepeatsInOneSittingCountOnce() {
        fun after(old: SkillRecord?, alone: Boolean) = SkillRecord.after(old, listOf(true), alone, t)
        var s = after(null, true); repeat(5) { s = after(s, true) }
        assertEquals(1, s.streak); assertEquals(Mastery.PRACTISING, s.level)
        repeat(2) { t += MasteryTracker.DAY_MS; s = after(s, true) }
        assertEquals(Mastery.MASTERED, s.level)
        val kept = s; t += SkillRecord.RETAIN_MS
        assertEquals(Mastery.RETAINED, after(kept, true).level); assertEquals(Mastery.DEVELOPING, after(kept, false).level)
    }

    @Test fun aStoryReadAloudIsNotReadingAlone() {
        val i = item("first_stories", "The bus"); val s = steps("first_stories", "The bus")
        fun day(help: Boolean): ItemRecord {
            var a = attempts().open(kid, i.id, false, s)
            if (help) a = a.hint(StepKind.STORY)
            a = a.answer(StepKind.ANSWER, Skill.STORIES, true).answer(StepKind.RECALL, Skill.STORIES, true)
            return finish(a).record.also { t += MasteryTracker.DAY_MS }
        }
        repeat(4) { day(help = true) }
        val helped = tracker().record(kid, i.id)!!
        assertEquals(Mastery.PRACTISING, helped.skills.getValue(Skill.STORIES).level); assertTrue(helped.level < Mastery.MASTERED)
        repeat(3) { day(help = false) }
        assertEquals(Mastery.MASTERED, tracker().record(kid, i.id)!!.skills.getValue(Skill.STORIES).level)
    }

    @Test fun oneDamagedRecordDoesNotLoseTheOthers() {
        play("letters_to_reading", "A", heard = false); play("letters_to_reading", "B", heard = false)
        fun damage(key: String) = store.putString(key, store.getString(key)!!.replaceFirst("[", "[{\"oops\":1},7,"))
        damage("mastery_v1_kid"); damage("stickers_v1_kid")
        assertEquals(setOf("letter:A", "letter:B"), tracker().all(kid).keys)
        play("letters_to_reading", "C", heard = false)
        assertEquals(3, tracker().all(kid).size); assertEquals(3, RewardBook(store, { t }).stickers(kid).size)
    }

    @Test fun recordsFromBeforeSkillsStillRead() {
        store.putString("mastery_v1_kid", """[{"id":"sound:b","lv":"MASTERED","st":3,"at":9,"ok":9,"hi":0,"ls":1,"du":5,"rv":0,"cr":1,"tr":true}]""")
        val r = tracker().record(kid, "sound:b")!!
        assertEquals(Mastery.MASTERED, r.level); assertTrue(r.skills.isEmpty())
        assertEquals("an old level is kept", Mastery.MASTERED, play("letter_sounds", "b", heard = false).record.level)
    }

    @Test fun contentNamesItsReviewerBeforeItLeavesDraft() {
        assertTrue(content.journeys.all { it.review == ContentReview.DRAFT } && content.phonemes.all { it.review == ContentReview.DRAFT })
        assertEquals(content.journeys.map { it.title } + "25 letter sounds", content.waitingForReview())
        val j = content.journeys[0]
        fun with(x: Journey) = content.copy(journeys = listOf(x) + content.journeys.drop(1))
        assertTrue(with(j.copy(review = ContentReview.APPROVED)).problems().any { "name of the reviewer" in it })
        val ok = with(j.copy(review = ContentReview.APPROVED, reviewedBy = "A teacher"))
        assertEquals(emptyList<String>(), ok.problems()); assertFalse(j.title in ok.waitingForReview())
    }
}
