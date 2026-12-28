package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.random.Random

class SortingTest {
    private val content = Content.parse(
        listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map { File(it) }.first { it.exists() }.readText()
    )
    private val science = content.journey("world_around_us")!!
    private fun rec(id: String, seen: Long = 0, level: Mastery = Mastery.DEVELOPING) = ItemRecord(id, level, 2, 4, 4, 0, seen, 0, 0, emptyMap())

    /** The group of each picture, worked out from the content and not from the question. */
    private fun Sorting.groupOf(emoji: String) = groups.single { g -> (g.things + g.newThings).any { it.emoji == emoji } }

    @Test fun everyQuestionHasExactlyOneRightAnswer() {
        for (item in science.items) for (fresh in listOf(false, true)) for (seed in 1L..300L) {
            val s = item.sorting!!
            for (kind in SortingQuestions.steps) {
                val q = SortingQuestions.ask(kind, s, Random(seed), seed, fresh)!!
                assertEquals(3, q.options.toSet().size); assertEquals(3, q.said.size)
                val right = q.options[q.answerIndex]
                when (kind) {
                    StepKind.SORT -> assertEquals(q.prompt, listOf(right), q.options.filter { s.groupOf(it).ask == q.prompt })
                    StepKind.ODD_ONE -> { val g = q.options.map { s.groupOf(it) }; assertEquals(1, g.count { it == s.groupOf(right) }); assertEquals(2, g.toSet().size) }
                    else -> assertEquals(s.groupOf(q.stimulus).label, right)
                }
                val asked = if (kind == StepKind.PLACE) q.stimulus else right
                assertEquals("new things only in the check-up", fresh, s.groups.any { g -> g.newThings.any { it.emoji == asked } })
                assertFalse(q.hint + q.prompt, "{it}" in q.hint + q.prompt + q.explanation + q.praise + q.speak)
            }
        }
    }

    @Test fun oneLessonIsAboutAllThreeGroups() {
        for (item in science.items) for (seed in 1L..50L) {
            val s = item.sorting!!
            val asked = SortingQuestions.steps.map { k -> SortingQuestions.ask(k, s, Random(seed), seed)!!.let { s.groupOf(if (k == StepKind.PLACE) it.stimulus else it.options[it.answerIndex]) } }
            assertEquals(3, asked.toSet().size)
        }
    }

    @Test fun theLessonHasItsStepsAndSkill() {
        for (i in science.items) {
            assertEquals(listOf(StepKind.MEET) + SortingQuestions.steps, QuestionFactory.lessonSteps(science, i))
            assertTrue(SortingQuestions.steps.all { Skill.of(it, i, false) == Skill.SORTING })
        }
    }

    @Test fun showWhatYouKnowUsesNewThings() {
        for (seed in 1L..100L) {
            val qs = CheckUp.questions(content, mapOf("science:alive" to rec("science:alive")), seed)
            assertEquals(3, qs.size); assertTrue(qs.all { it.skill == Skill.SORTING && it.itemId == "science:alive" })
        }
    }

    @Test fun scienceGetsItsTurnAfterMathsAndThenReadingGoesOn() {
        val read = listOf("letter:A", "letter:B", "letter:C").mapIndexed { n, id -> rec(id, 10L + n) }
        val maths = listOf("number:1", "number:2", "number:3").mapIndexed { n, id -> rec(id, 20L + n) }
        fun next(l: List<ItemRecord>) = NextUp.pick(content, l.associateBy { it.itemId }, 99)!!
        assertEquals("number:1", next(read).item.id)
        assertEquals("science:alive", next(read + maths).item.id); assertEquals("Let's do some science now.", next(read + maths).why)
        assertEquals("letter:D", next(read + maths + rec("science:alive", 30)).item.id)
    }

    @Test fun onlySubjectsWithAnOrderHaveAStartingCheck() =
        assertEquals(listOf("reading", "maths"), content.paths.filter { StartCheck.canCheck(content, it) }.map { it.id })

    @Test fun theValidatorCatchesBadGroups() {
        val s = science.items[0].sorting!!
        fun bad(x: Sorting) = SortingQuestions.problems("x", x)
        assertTrue(bad(s).isEmpty())
        assertTrue(bad(s.copy(groups = s.groups.take(2))).any { "three groups" in it })
        val twice = s.groups[1].copy(things = s.groups[1].things + s.groups[0].things[0])
        assertTrue(bad(s.copy(groups = listOf(s.groups[0], twice, s.groups[2]))).any { "two places" in it })
        assertTrue(bad(s.copy(groups = s.groups.map { it.copy(newThings = emptyList()) })).any { "a new one" in it })
        assertTrue(bad(s.copy(ask = "What is it")).isNotEmpty())
    }
}
