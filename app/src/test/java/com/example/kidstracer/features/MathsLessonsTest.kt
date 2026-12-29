package com.example.kidstracer.features

import com.example.kidstracer.features.abacus.Abacus
import com.example.kidstracer.features.abacus.AbacusKind
import com.example.kidstracer.features.learning.Content
import com.example.kidstracer.features.learning.Dots
import com.example.kidstracer.features.learning.Fact
import com.example.kidstracer.features.learning.LearningItem
import com.example.kidstracer.features.learning.Question
import com.example.kidstracer.features.learning.QuestionFactory
import com.example.kidstracer.features.learning.Skill
import com.example.kidstracer.features.learning.StepKind
import com.example.kidstracer.features.learning.SumKind
import com.example.kidstracer.features.learning.VoiceAnswers
import com.example.kidstracer.features.learning.WordProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class MathsLessonsTest {
    private val content: Content by lazy {
        Content.parse(listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map(::File).first { it.exists() }.readText())
    }
    private val bonds get() = content.journey("number_bonds")!!
    private val sums get() = content.journey("adding_and_taking_away")!!.let { j -> j.copy(items = j.items.filter { it.sums != null }) }   // make ten: NumberIdeasTest
    private val teens get() = content.journey("numbers_to_20")!!
    private fun ask(kind: StepKind, item: LearningItem, lesson: Long): Question = QuestionFactory.forStep(kind, item, sums.items, Random(lesson), lesson)!!
    private fun Question.right() = options[answerIndex]

    /** Works the answer out again from what the child sees, without using the app's own sum. */
    private fun solve(q: Question): Int {
        val n = Regex("\\d+").findAll(if (q.kind == StepKind.SUM || q.kind == StepKind.MISSING) q.stimulus else q.prompt).map { it.value.toInt() }.toList()
        assertEquals("${q.prompt} ${q.stimulus}", 2, n.size)
        return when (q.kind) {
            StepKind.SHOW -> q.dots!!.cells.let { c ->
                if (Dots.Cell.EMPTY in c && "more dots" in q.prompt) c.count { it == Dots.Cell.EMPTY }
                else c.count { it == Dots.Cell.BLUE || it == Dots.Cell.ORANGE }
            }
            StepKind.PROBLEM -> q.hintPicture.split("\n").map { it.split(" ").size }.let { rows -> if (rows.size == 2) rows.sum() else rows[0] - n[1] }
            StepKind.SUM -> if ("+" in q.stimulus) n[0] + n[1] else n[0] - n[1]
            else -> if ("+" in q.stimulus) n[1] - n[0] else n[0] - n[1]
        }
    }

    @Test fun everySumThatCanBeAskedIsRightWhenWorkedOutAgainFromTheScreen() {
        for (j in listOf(bonds, sums)) for (item in j.items) for (kind in QuestionFactory.lessonSteps(j, item) - StepKind.MEET) for (lesson in 1L..300L) {
            val q = ask(kind, item, lesson)
            val at = "${item.id} $kind: ${q.prompt} ${q.stimulus} ${q.options}"
            assertEquals(at, solve(q), q.right().toInt())
            assertEquals(at, 3, q.options.toSet().size)
            assertTrue(at, q.options.all { it.toInt() in 1..20 })
            assertTrue(at, q.hint.isNotBlank() && q.explanation.isNotBlank())
            assertEquals("a spoken answer counts too", VoiceAnswers.Result.Picked(q.answerIndex, q.right()), VoiceAnswers.match(q, listOf(q.right())))
        }
    }

    @Test fun everyListedSumStaysInItsRange() {
        for (i in bonds.items + sums.items) {
            val r = i.sums!!
            assertEquals(r.facts().size, r.facts().toSet().size)
            for (f in r.facts()) {
                val whole = if (f.kind == SumKind.ADD) f.answer else f.a
                assertTrue("${i.id} $f", whole in r.low..r.high && f.answer >= 1 && f.b in 1..10)
            }
        }
        assertEquals(10, sums.items[0].sums!!.facts().size)      // 1+1 1+2 2+1 1+3 2+2 3+1 1+4 2+3 3+2 4+1
        assertEquals("easy ones come first", sums.items.map { it.sums!!.level }.sorted(), sums.items.map { it.sums!!.level })
    }

    @Test fun oneLessonNeverAsksTheSameSumTwiceAndTheNextLessonHasOthers() {
        for (j in listOf(bonds, sums)) for (item in j.items) {
            val kinds = QuestionFactory.lessonSteps(j, item).filter { it in QuestionFactory.sumSteps }
            val lessons = (1L..50L).map { l -> kinds.map { QuestionFactory.factFor(it, item.sums!!, l) } }
            lessons.forEach { assertEquals("${item.id} $it", it.size, it.toSet().size) }
            if (j === sums) for (l in 1L..50L) {
                val shown = QuestionFactory.examples(item.sums!!, l)
                assertEquals("one example of each kind", item.sums!!.kinds, shown.map { it.kind }); assertTrue(shown.none { it in lessons[l.toInt() - 1] })
            }
            assertTrue("${item.id} changes", lessons.toSet().size > 1)
        }
        assertEquals("the same lesson reopened is the same", ask(StepKind.SUM, sums.items[2], 9), ask(StepKind.SUM, sums.items[2], 9))
    }

    @Test fun theRightAnswerIsNotAlwaysTheMiddleOne() {
        val places = (1L..300L).map { ask(StepKind.SUM, sums.items[2], it) }.map { q -> q.options.map { it.toInt() }.sorted().indexOf(q.right().toInt()) }
        for (p in 0..2) assertTrue("place $p", places.count { it == p } > 30)
    }

    @Test fun wordProblemsReadWellAndMatchTheirPicture() {
        for (item in sums.items) for (lesson in 1L..100L) {
            val q = ask(StepKind.PROBLEM, item, lesson)
            assertFalse(q.prompt, "{" in q.prompt || Regex("\\b1\\b").containsMatchIn(q.prompt))
            assertEquals("the picture would give the sum away, so it waits for the hint", 1, item.sums!!.problems.map { it.emoji }.distinct().count { it == q.stimulus })
            val shown = q.hintPicture.split(" ", "\n").toSet()
            assertEquals("one kind of thing", 1, shown.size)
            assertEquals("the picture is of the story", 1, item.sums!!.problems.count { it.emoji in shown && it.text.substringAfterLast("}").take(12) in q.prompt })
        }
    }

    @Test fun mixedLessonsAlwaysHaveBothKindsAndThePartsHaveEveryPair() {
        val mixed = sums.items.filter { it.sums!!.kinds.size == 2 }
        assertEquals(2, mixed.size)
        for (i in mixed) for (l in 1L..100L) assertEquals(i.id, 2, QuestionFactory.sumSteps.map { QuestionFactory.factFor(it, i.sums!!, l).kind }.toSet().size)
        assertEquals(listOf("1 and 4 make 5.", "2 and 3 make 5."), QuestionFactory.examples(bonds.items[2].sums!!, 1).map(QuestionFactory::inWords))
    }

    @Test fun dotsAreShownAsFivesAndTens() {
        assertEquals(20, Dots(13).cells.size); assertEquals(13, Dots(13).cells.count { it == Dots.Cell.BLUE })
        assertEquals(10, Dots(10).cells.size); assertEquals(20, Dots(8, orange = 5).cells.size)
        val take = Dots(5, crossed = 2).cells
        assertEquals(listOf(3, 2), listOf(take.count { it == Dots.Cell.BLUE }, take.count { it == Dots.Cell.CROSSED }))
        assertEquals(listOf(Dots.Cell.BLUE, Dots.Cell.BLUE, Dots.Cell.EMPTY), Dots(2, boxes = 3).cells)
        assertEquals("a screen reader is not told the answer", "ten dots, then 3 dots", Dots(13).spoken)
        assertEquals("8 blue dots, 5 orange dots", Dots(8, orange = 5).spoken)
    }

    @Test fun numbersToTwentyShowTensAndOnes() {
        assertEquals((11..20).toList(), teens.items.map { it.quantity })
        assertEquals("One ten and three more.", QuestionFactory.tens(13)); assertEquals("Two tens.", QuestionFactory.tens(20))
        for (i in teens.items) {
            assertTrue(StepKind.ABACUS in QuestionFactory.lessonSteps(teens, i))
            assertEquals(i.quantity, QuestionFactory.count(i, teens.items, Random(1))!!.dots!!.blue)
            val a = Abacus(AbacusKind.COUNTING_FRAME, 2)
            repeat(i.quantity / 10) { a.addBead(0) }; repeat(i.quantity % 10) { a.addBead(1) }
            assertEquals(i.quantity, a.value)
        }
        val full = Abacus(AbacusKind.COUNTING_FRAME, 2).apply { repeat(15) { addBead(1) } }
        assertEquals("a rod holds ten", 10, full.value)
        assertEquals("Remember! Which number comes just after twelve?", QuestionFactory.recall(teens.items[2], teens.items, Random(1)).prompt)
    }

    @Test fun compareHasOneRightAnswer() {
        val asked = mutableSetOf<String>()
        for (j in listOf(content.journey("numbers_to_maths")!!, teens)) for (i in j.items) for (seed in 1..30) {
            val q = QuestionFactory.compare(i, j.items, Random(seed))!!
            val n = q.options.map { it.toInt() }
            assertEquals(3, n.toSet().size)
            assertEquals(i.id, if ("biggest" in q.prompt) n.max() else n.min(), q.right().toInt()); assertEquals(i.symbol, q.right())
            asked += q.prompt
        }
        assertEquals(2, asked.size)
    }

    @Test fun understandingAndCalculatingAreDifferentSkills() {
        val i = sums.items[0]
        assertEquals(Skill.MATHS_PICTURES, Skill.of(StepKind.SHOW, i, false)); assertEquals(Skill.MATHS_STORIES, Skill.of(StepKind.PROBLEM, i, false))
        assertEquals(Skill.CALCULATING, Skill.of(StepKind.SUM, i, false)); assertEquals(Skill.CALCULATING, Skill.of(StepKind.MISSING, i, false))
        assertEquals(Skill.TENS, Skill.of(StepKind.ABACUS, teens.items[0], false)); assertEquals(Skill.COMPARING, Skill.of(StepKind.COMPARE, teens.items[0], false))
        for (j in content.journeys) for (i in j.items) for (s in QuestionFactory.lessonSteps(j, i) - StepKind.MEET - StepKind.TRACE - StepKind.STORY - StepKind.PREDICT) assertNotEquals("${i.id}: $s maps to a skill", null, Skill.of(s, i, false))
        assertTrue("pictures come before signs", sums.steps.indexOf(StepKind.SHOW) < sums.steps.indexOf(StepKind.SUM))
    }

    @Test fun theValidatorCatchesBadSums() {
        fun with(low: Int, high: Int, vararg p: WordProblem) = content.copy(paths = emptyList(), newWords = emptyList(), newWho = emptyList(), newWhere = emptyList(), journeys = listOf(sums.copy(items = listOf(sums.items[0].let { i ->
            i.copy(sums = i.sums!!.copy(low = low, high = high, problems = p.toList()))
        })))).problems()
        val ok = WordProblem(SumKind.ADD, "🐦", "{a} birds and {b} birds. How many?")
        assertEquals(emptyList<String>(), with(2, 5, ok))
        assertTrue(with(2, 25, ok).any { "between 2 and 20" in it })
        assertTrue(with(2, 2, ok).any { "different sums" in it })
        assertTrue(with(2, 5).any { "no word problem" in it })
        assertTrue(with(2, 5, ok.copy(text = "{a} birds. How many?")).any { "once each" in it })
        assertTrue(with(2, 5, ok.copy(text = "{b} birds and {a} birds. How many?")).any { "once each" in it })
        assertTrue(with(2, 5, ok.copy(text = "{a} birds, 3 cats and {b} birds. How many?")).any { "fixed number" in it })
        assertEquals("5 take away 2 leaves 3.", QuestionFactory.inWords(Fact(SumKind.TAKE_AWAY, 5, 2)))
    }
}
