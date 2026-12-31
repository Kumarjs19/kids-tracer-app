package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class QuizAndCalendarTest {
    private val content = Content.parse(listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map(::File).first { it.exists() }.readText())
    private val quizzes = content.journeys.flatMap { j -> j.items.mapNotNull { i -> i.quiz?.let { Triple(j, i, it) } } }

    @Test fun everyCollectionAsksFairQuestions() {
        assertEquals(121, quizzes.size)
        for ((j, i, z) in quizzes) {
            assertEquals(listOf(StepKind.MEET, StepKind.QUIZ), QuestionFactory.lessonSteps(j, i))
            assertEquals(z.skill, Skill.of(StepKind.QUIZ, i, false))
            for (seed in 1..60) {
                val l = Quizzes.ask(z, Random(seed)); assertEquals(l, Quizzes.ask(z, Random(seed)))
                assertTrue(i.id, l.size in 2..Quizzes.PARTS); assertEquals("no answer comes twice", l.size, l.map { it.options[it.answerIndex] }.toSet().size)
                for (q in l) {
                    assertTrue(q.options.size in 2..3); assertEquals(q.options.size, q.options.toSet().size)
                    assertFalse("nothing to read out is left as a gap", Quizzes.BLANK in q.speak)
                    if (z.sameSound) assertFalse("hearing it proves nothing", q.canSay) else assertTrue(VoiceAnswers.sayable(q).all { it in q.speak })
                    if (q.canSay) VoiceAnswers.sayable(q).forEachIndexed { n, w -> assertEquals("${i.id} $w", VoiceAnswers.Result.Picked(n, w), VoiceAnswers.match(q, listOf(w))) }
                }
            }
        }
    }

    /** Every sum that is shown after an answer is worked out here again, and the last one gives the right answer. */
    @Test fun theSumsInStoriesAreRight() {
        val sum = Regex("(\\d+) ([+−×÷]) (\\d+) = (\\d+)"); val stories = quizzes.filter { it.first.id == "story_sums" }; assertEquals(6, stories.size)
        for ((_, i, z) in stories) for (c in z.cards) {
            val found = sum.findAll(c.because).map { m -> val (a, o, b, r) = m.destructured
                assertEquals(c.because, r.toInt(), when (o) { "+" -> a.toInt() + b.toInt(); "−" -> a.toInt() - b.toInt(); "×" -> a.toInt() * b.toInt(); else -> { assertEquals(0, a.toInt() % b.toInt()); a.toInt() / b.toInt() } }); r }.toList()
            assertEquals("${i.id}: ${c.ask}", c.right, found.last()); assertEquals(i.id, if (i.id == "story_sum:two") 2 else 1, found.size)
        }
    }

    /** The answers to the charts are counted here again. */
    @Test fun theAnswersToTheChartsAreRight() {
        val cards = quizzes.flatMap { it.third.cards }.filter { it.chart.isNotEmpty() }; assertEquals(19, cards.size)
        for (c in cards) {
            val n = c.chart.associate { it.name to it.count }; val more = Regex("more (\\w+) than (\\w+)").find(c.ask)
            val right = when {
                "most" in c.ask -> n.maxByOrNull { it.value }!!.key
                "fewest" in c.ask -> n.minByOrNull { it.value }!!.key
                more != null -> "${n.getValue(more.groupValues[1]) - n.getValue(more.groupValues[2])}"
                "altogether" in c.ask -> "${n.values.sum()}"
                else -> "${c.chart.single { it.emoji == c.emoji }.count}"
            }
            assertEquals(c.ask, right, c.right)
        }
        val z = quizzes.first { it.second.id == "data:picture" }.third; val f = Quizzes.ask(z, Random(1)).first().figure!!
        assertTrue("the picture is there and does not tell the answer", f.chart.isNotEmpty() && f.spoken.none { it.isDigit() })
    }

    @Test fun aTaleIsHeardFromStartToEndAndItsWordsStayHidden() {
        val tales = quizzes.filter { it.third.tale.isNotEmpty() }; assertEquals(16, tales.size)
        for ((j, i, z) in tales) {
            assertTrue(j.id in listOf("listening_stories", "more_listening_stories")); assertEquals(Skill.TALES, z.skill)
            val l = Quizzes.ask(z, Random(3)); assertEquals("all of them, in the order of the story", z.cards.map { it.right }, l.map { it.options[it.answerIndex] })
            l.forEachIndexed { n, _ -> assertTrue(i.id, z.tale[z.cards[n].line] in Quizzes.hint(z, n)) }
            assertTrue("nothing on the first page tells an answer", z.show.none { s -> z.cards.any { it.right.equals(s.word, ignoreCase = true) } })
        }
        val z = tales[0].third
        assertTrue(Quizzes.problems("x", z.copy(cards = z.cards.reversed())).any { "follow the tale" in it })
        assertEquals("other hints stay as they are", quizzes[0].third.hint, Quizzes.hint(quizzes[0].third, 0))
    }

    @Test fun aSentenceIsSaidWholeOnlyWhenItsSpellingIsAsked() {
        val sea = quizzes.first { it.second.id == "word:same_sound" }.third; val opts = Quizzes.ask(sea, Random(1)).first()
        assertTrue(opts.options[opts.answerIndex] in opts.speak)
        assertTrue(Quizzes.problems("x", sea.copy(cards = sea.cards + sea.cards[0])).any { "twice" in it })
        assertTrue(Quizzes.problems("x", sea.copy(cards = sea.cards + QuizCard("🐱", "What is a cat?", "", "cat", listOf("dog"), "."))).any { "gives the answer away" in it })
        for ((ask, bad) in listOf("What does a avocado have?" to true, "Who has an dog?" to true, "What does an avocado have?" to false, "Who has a unicorn, an hour or a dog?" to false))
            assertEquals(ask, bad, Quizzes.problems("x", sea.copy(cards = sea.cards + QuizCard("🐱", ask, "", "cat", listOf("cup"), "."))).any { "a and an" in it })
    }

    @Test fun daysAndMonthsAreRight() {
        val days = CalendarTasks.DAYS; val months = CalendarTasks.MONTHS
        assertEquals(365, CalendarTasks.LENGTHS.sum())
        // 1 January 2027 is a Friday, so 29 January is one too.
        val jan = MonthPage("January", 31, 5); assertEquals("Friday", jan.day(1)); assertEquals("Friday", jan.day(29)); assertEquals("Sunday", jan.day(31)); assertEquals(6, jan.rows); assertEquals(4, MonthPage("February", 28, 0).rows)
        for (seed in 1..300) for (g in listOf(ShapeGoal.DAYS, ShapeGoal.MONTHS, ShapeGoal.TOMORROW, ShapeGoal.PAGE, ShapeGoal.WHERE)) {
            val l = ShapeTasks.ask(g, Random(seed)); assertEquals(3, l.size)
            for (q in l) {
                val right = q.options[q.answerIndex]; assertEquals("$g ${q.prompt} ${q.options}", 3, q.options.toSet().size); assertEquals(g.step, q.kind)
                val names = if (g == ShapeGoal.MONTHS) months else days
                val said = Regex("[A-Z][a-z]+").findAll(q.prompt).map { it.value }.filter { it in names }.toList()
                val n = Regex("\\d+").find(q.prompt)?.value?.toInt()
                fun at(by: Int) = names[(names.indexOf(said[0]) + by + names.size) % names.size]
                when {
                    " comes after number" in q.prompt -> assertEquals(q.figure!!.page!!.day(n!! + 1), right)
                    " comes after " in q.prompt || "is tomorrow" in q.prompt || " between " in q.prompt -> assertEquals(at(1), right)
                    " comes before " in q.prompt || "yesterday" in q.prompt -> assertEquals(at(-1), right)
                    "the day after" in q.prompt -> assertEquals(at(2), right)
                    "How many days" in q.prompt -> assertEquals(CalendarTasks.LENGTHS[months.indexOf(said[0])], right.toInt())
                    "one week after" in q.prompt -> { assertEquals(n!! + 7, right.toInt()); assertTrue(right.toInt() <= q.figure!!.page!!.days) }
                    g == ShapeGoal.PAGE -> { assertEquals(q.figure!!.page!!.day(n!!), right); assertEquals(n, q.figure!!.page!!.mark) }
                    else -> { val s = q.figure!!.spot!!; assertEquals(s.words, right); assertTrue(q.options.none { o -> setOf(s, BallSpot.values().first { it.words == o }) in CalendarTasks.CLOSE }); assertFalse("the picture is not told", right in q.figure!!.spoken) }
                }
            }
        }
    }

    @Test fun kannadaDaysAndMonthsAreFoundByAClue() {
        val kn = Kannada.parse(listOf("src/main/assets/kannada.json", "app/src/main/assets/kannada.json").map(::File).first { it.exists() }.readText())
        val names = kn.items.filter { it.kind == KnKind.NAME }; assertEquals(7 + 12 + 8 + 8 + 4, names.size)
        for (s in kn.sets.filter { it.items[0].kind == KnKind.NAME }) {
            val l = kn.lesson(s, emptyList(), Random(4)); assertTrue(l.none { it.step == KnStep.WRITE })
            for (p in l.filter { it.step != KnStep.MEET }) { assertEquals(3, p.options.toSet().size); assertTrue(p.right in p.options); assertFalse(p.item.word in p.item.clue) }
        }
        fun said(word: String) = names.first { it.word == word }.clueSaid
        assertEquals("Sunday" to "", said("ಭಾನುವಾರ")); assertEquals("The month after" to "ಚೈತ್ರ", said("ವೈಶಾಖ")); assertEquals("It goes together with" to "ಹಣ್ಣು", said("ಹಂಪಲು"))
    }
}
