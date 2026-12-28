package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.random.Random

class SlipTest {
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
    private fun item(id: String) = content.journeys.flatMap { it.items }.first { it.id == id }
    private fun q(answer: String, vararg wrong: String, said: List<String> = emptyList()) = Question(StepKind.FIND, "?", "", listOf(answer) + wrong, 0, "", "Because.", said = said)

    @Test fun sumsShowWhichMistakeItWas() {
        for (id in listOf("sums:take-10", "sums:add-10").filter { i -> content.journeys.any { j -> j.items.any { it.id == i } } }.ifEmpty { listOf("sums:take-5", "sums:add-5") }) for (lesson in 1L..100L) {
            val i = item(id); val f = QuestionFactory.factFor(StepKind.SUM, i.sums!!, lesson)
            val plus = f.a + f.b; val minus = kotlin.math.abs(f.a - f.b); val right = f.answer; val other = if (right == plus) minus else plus
            fun of(n: Int) = Slip.of(StepKind.SUM, i, q("$right", "$n"), 1, lesson)
            if (other != right && other !in listOf(f.a, f.b, right - 1, right + 1)) assertEquals("$f", Slip.OTHER_SIGN, of(other))
            if (right + 1 !in listOf(f.a, f.b, other)) assertEquals("$f", Slip.ONE_OFF, of(right + 1))
            if (f.a !in listOf(right - 1, right, right + 1, other)) assertEquals("$f", Slip.COPIED, of(f.a))
            if (f.a == right + 1 || f.a == right - 1) assertNull("two reasons fit, so none is given", of(f.a))
            assertNull(of(99)); assertNull("right is no slip", Slip.of(StepKind.SUM, i, q("$right", "99"), 0, lesson))
        }
    }

    @Test fun readingShowsWhatWasOverlooked() {
        val cat = item("word:cat")
        assertEquals(Slip.FIRST_LETTER, Slip.of(StepKind.READ, cat, q("🐱", "🧢", "🐶", said = listOf("cat", "cap", "dog")), 1, 0))
        assertNull(Slip.of(StepKind.READ, cat, q("🐱", "🧢", "🐶", said = listOf("cat", "cap", "dog")), 2, 0))
        val s = content.journey("first_sentences")!!
        for (seed in 1L..30L) {
            val i = s.items[0]; val x = QuestionFactory.sentence(i, s.items, Random(seed))!!
            val part = x.options.indices.filter { it != x.answerIndex && Slip.of(StepKind.SENTENCE, i, x, it, 0) == Slip.PART_SENTENCE }
            assertEquals("two pictures are half right, one is not", 2, part.size)
        }
    }

    @Test fun lookAlikesComeFromTheContent() {
        val i = content.journeys.flatMap { it.items }.first { it.confusableWith.isNotEmpty() && it.quantity == 0 && it.cue.isNotBlank() }
        assertEquals(Slip.LOOK_ALIKE, Slip.of(StepKind.FIND, i, q(i.symbol, i.confusableWith[0], "?"), 1, 0))
        assertNull(Slip.of(StepKind.FIND, i, q(i.symbol, i.confusableWith[0], "?"), 2, 0))
    }

    @Test fun aPatternIsSavedAndShownOnlyWhenItComesBack() {
        val s = Store(); val attempts = LessonAttempts(s, { 5L }, { "a1" }); val i = item("sums:take-5")
        val a = attempts.open("kid", i.id, false, listOf(StepKind.SUM, StepKind.SHOW))
            .answer(StepKind.SUM, Skill.CALCULATING, false, Slip.OTHER_SIGN).answer(StepKind.SHOW, Skill.MATHS_PICTURES, true, Slip.ONE_OFF)
        attempts.save("kid", a)
        assertEquals("kept when the app closes, and only for a wrong answer", listOf(Slip.OTHER_SIGN, null), attempts.all("kid")[0].answers.map { it.slip })
        fun shown() = LessonSummary.of(content, MasteryTracker(s).all("kid"), 9).slips
        MasteryTracker(s) { 10 }.apply("kid", a.outcome()); assertTrue(shown().isEmpty())
        MasteryTracker(s) { 20 }.apply("kid", a.copy(id = "a2").outcome())
        assertEquals(listOf(Slip.OTHER_SIGN to 2), shown())
        assertEquals(2, MasteryTracker(s).record("kid", i.id)!!.mistakes["answer"])
        assertTrue(LessonSummary.of(content, MasteryTracker(s).all("other"), 9).slips.isEmpty())
    }

    @Test fun theChildHearsWhatToLookAtAndStillTheReason() {
        assertEquals("Good try! So close! Just one away. Because.", VoiceAnswers.feedback(q("1", "2"), false, true, Slip.ONE_OFF))
        assertEquals("Good try! Let's look again. Because.", VoiceAnswers.feedback(q("1", "2"), false, true))
    }
}
