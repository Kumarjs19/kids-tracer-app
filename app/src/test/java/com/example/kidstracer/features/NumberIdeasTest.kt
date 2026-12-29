package com.example.kidstracer.features

import com.example.kidstracer.features.learning.Content
import com.example.kidstracer.features.learning.Dots
import com.example.kidstracer.features.learning.IdeaKind
import com.example.kidstracer.features.learning.LearningItem
import com.example.kidstracer.features.learning.NumberIdea
import com.example.kidstracer.features.learning.NumberIdeas
import com.example.kidstracer.features.learning.Question
import com.example.kidstracer.features.learning.QuestionFactory
import com.example.kidstracer.features.learning.Skill
import com.example.kidstracer.features.learning.StepKind
import com.example.kidstracer.features.learning.VoiceAnswers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class NumberIdeasTest {
    private val content: Content by lazy {
        Content.parse(listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map(::File).first { it.exists() }.readText())
    }
    private val items: List<Pair<com.example.kidstracer.features.learning.Journey, LearningItem>> get() = content.journeys.flatMap { j -> j.items.filter { it.idea != null }.map { j to it } }
    private fun numbers(s: String) = Regex("\\d+").findAll(s).map { it.value.toInt() }.toList()

    /** Which answers fit, worked out from what is on the screen and not from the app's own answer. */
    private fun fits(i: NumberIdea, q: Question, option: String): Boolean {
        val n = option.toIntOrNull(); val said = numbers(q.prompt); val sum = numbers(q.stimulus); val line = q.line
        return when (i.kind) {
            IdeaKind.LINE -> when (q.kind) {
                StepKind.SHOW -> n == line!!.arrow
                StepKind.MISSING -> n == (said[0] + said[1]) / 2 && said[1] - said[0] == 2
                else -> n == sum.last() - 1 && sum.zipWithNext().all { (a, b) -> a - b == 1 }
            }
            IdeaKind.FORWARD, IdeaKind.BACK -> { val way = if (i.kind == IdeaKind.FORWARD) 1 else -1
                when (q.kind) {
                    StepKind.SHOW -> n == line!!.from!! + line.hops * line.hop && line.from == said[0] && line.hops == said[1] && line.hop == way
                    StepKind.MISSING -> said[0] + way * n!! == said[1]
                    else -> n == sum[0] + way * sum[1] && ("+" in q.stimulus) == (way == 1)
                }
            }
            IdeaKind.MAKE_TEN -> when (q.kind) {
                StepKind.SHOW -> n == q.dots!!.cells.count { it == Dots.Cell.EMPTY }
                StepKind.MISSING -> sum[0] + sum[1] == sum[2] + n!!
                else -> n == sum[0] + sum[1]
            }
            IdeaKind.COUNT_IN -> when (q.kind) {
                StepKind.SHOW -> n == line!!.hops * line.hop && line.hop == i.step
                StepKind.MISSING -> n!! - sum[1] == i.step && sum[2] - n == i.step && sum[1] - sum[0] == i.step
                else -> n == numbers(q.prompt).single() * i.step && q.hintPicture.split(" ").size * i.step == n
            }
            IdeaKind.PAIRS -> when (q.kind) {
                StepKind.SHOW -> { val dots = q.stimulus.split(" ", "\n").size; dots == said[0] && option == (if (dots % 2 == 0) "even" else "odd") }
                StepKind.SUM -> n!! % 2 == 1
                else -> n!! % 2 == 0
            }
        }
    }

    @Test fun everyQuestionHasExactlyOneAnswerThatFitsTheScreen() {
        assertEquals(13, items.size)
        for ((j, item) in items) for (kind in QuestionFactory.lessonSteps(j, item) - StepKind.MEET) {
            val seen = mutableSetOf<Pair<String, String>>()
            for (lesson in 1L..600L) {
                val q = QuestionFactory.forStep(kind, item, j.items, Random(lesson), lesson)!!
                val at = "${item.id} $kind: ${q.prompt} ${q.stimulus} ${q.line} ${q.options}"
                assertEquals(at, listOf(q.options[q.answerIndex]), q.options.filter { fits(item.idea!!, q, it) })
                assertEquals(at, if (item.idea!!.kind == IdeaKind.PAIRS && kind == StepKind.SHOW) 2 else 3, q.options.toSet().size)
                assertFalse(at, "{" in q.prompt || " 1 jumps" in q.explanation)
                assertEquals(at, VoiceAnswers.Result.Picked(q.answerIndex, q.options[q.answerIndex]), VoiceAnswers.match(q, listOf(q.options[q.answerIndex])))
                q.line?.let { l ->
                    val answer = q.options[q.answerIndex].toInt()
                    if (kind == StepKind.SHOW) assertFalse("$at prints the answer", answer in l.labels)
                    if (kind == StepKind.SHOW && item.idea!!.kind == IdeaKind.LINE && answer > 4) assertFalse("$at says the answer", answer in numbers(l.spoken))
                    assertTrue(at, l.labels.all { it in 0..l.max })
                }
                seen += Pair(q.prompt + q.stimulus + q.line + q.dots, q.options[q.answerIndex])
            }
            assertTrue("${item.id} $kind changes", seen.size >= 4)
        }
    }

    @Test fun aLessonDoesNotRepeatAJumpOrTheExample() {
        for ((_, item) in items.filter { it.second.idea!!.kind in listOf(IdeaKind.FORWARD, IdeaKind.BACK) }) for (l in 1L..200L) {
            val i = item.idea!!
            val hop = NumberIdeas.ask(StepKind.SHOW, i, Random(l), l)!!.line!!.let { listOf(it.from!!, it.hops) }
            val sum = numbers(NumberIdeas.ask(StepKind.SUM, i, Random(l), l)!!.stimulus)
            assertTrue("${item.id} $hop $sum", hop != sum && hop != i.example && sum != i.example)
        }
    }

    @Test fun skillsAreKeptApart() {
        fun idea(id: String) = items.first { it.second.id == id }.second
        assertEquals(Skill.NUMBER_LINE, Skill.of(StepKind.SHOW, idea("line:on-10"), false)); assertEquals(Skill.CALCULATING, Skill.of(StepKind.SUM, idea("line:on-10"), false))
        assertEquals(Skill.PATTERNS, Skill.of(StepKind.SUM, idea("pattern:odd-10"), false)); assertEquals(Skill.MATHS_STORIES, Skill.of(StepKind.PROBLEM, idea("pattern:2"), false))
        assertEquals(Skill.TENS, Skill.of(StepKind.SHOW, idea("ten:98"), false))
        assertEquals(null, Skill.of(StepKind.MEET, idea("ten:98"), false))
    }

    @Test fun badIdeasAreCaught() {
        val i = items.first { it.second.id == "pattern:2" }.second.idea!!
        fun problems(n: NumberIdea) = NumberIdeas.problems("x", n)
        assertEquals(emptyList<String>(), problems(i))
        assertTrue(problems(i.copy(teach = "Count.")).any { "example is not in" in it })
        assertTrue(problems(i.copy(example = emptyList())).any { "example numbers" in it })
        assertTrue(problems(i.copy(high = 19)).any { "out of range" in it })
        assertTrue(problems(i.copy(high = 6)).any { "too few" in it })
        assertTrue(problems(i.copy(story = "Bikes?")).any { "one {n}" in it })
    }
}
