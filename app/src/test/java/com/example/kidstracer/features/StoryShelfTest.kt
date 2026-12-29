package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.ui.art.StoryArt
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.random.Random

class StoryShelfTest {
    private fun asset(name: String) = listOf("src/main/assets/$name", "app/src/main/assets/$name").map(::File).first { it.exists() }.readText()
    private val content = Content.parse(asset("learning_journeys.json"))
    private val shelf = StoryShelf.parse(asset("story_shelf.json"))
    private val day = MasteryTracker.DAY_MS
    private val yes = listOf(true, true, true); private val no = listOf(false, false, true); private val two = listOf(true, false, true)

    @Test fun everyStoryUsesOnlyTaughtWordsAndEveryAnswerHasItsLine() {
        val items = content.journeys.flatMap { it.items }
        val taught = (items.filter { it.blend.isNotEmpty() || it.gap != null } + items.flatMap { it.fresh }).map { it.symbol }.toSet() + items.flatMap { it.truths }.flatMap { t -> (t.wrong + t.right + t.text).flatMap { it.lowercase().split(Regex("[^a-z]+")) } }
        val teams = items.flatMap { it.teams }.flatMap { it.words }.filter { it.canRead }.map { it.word }.toSet()
        assertEquals(emptyList<String>(), shelf.problems(taught - "", teams))
        assertEquals(20, shelf.stories.size); assertEquals(ContentReview.DRAFT, shelf.review)
        // The reserved words of the check-up stay new.
        assertTrue(shelf.stories.flatMap { it.lines }.none { l -> content.newWords.any { Regex("\\b${it.symbol}\\b").containsMatchIn(l.lowercase()) } })
        // Every line has a drawn picture to show at the end.
        assertEquals(emptyList<String>(), shelf.stories.flatMap { s -> s.show.zip(StoryArt.of(s.show)).filter { it.second == null }.map { "${s.id}: ${it.first}" } })
    }

    @Test fun theNextStoryFollowsHowTheLastOneWent() {
        var p = ShelfPlace(); val first = shelf.next(p)!!
        assertEquals(1, first.level); assertEquals("a reader starts further on", 3, shelf.next(p, 3)!!.level)
        p = shelf.after(p, first, yes, false, day); assertEquals("read alone: harder", 2, p.level); assertEquals(2, shelf.next(p)!!.level)
        p = shelf.after(p, shelf.next(p)!!, yes, true, day); assertEquals("read to the child: the same", 2, p.level)
        p = shelf.after(p, shelf.next(p)!!, two, false, day); assertEquals("nearly: the same", 2, p.level)
        p = shelf.after(p, shelf.next(p)!!, no, false, day); assertEquals("one bad day: the same", 2, p.level); assertTrue(p.hard)
        p = shelf.after(p, shelf.next(p)!!, no, false, day); assertEquals("two in a row: easier", 1, p.level); assertFalse(p.hard)
        repeat(3) { p = shelf.after(p, shelf.next(p)!!, no, false, day) }
        assertEquals("never under the first level", 1, p.level)
        var top = ShelfPlace(level = 5); repeat(6) { top = shelf.after(top, shelf.next(top)!!, yes, false, day) }
        assertEquals(5, top.level)
    }

    @Test fun aStoryIsNewWhileThereIsOneAndAMemoryIsNotProgress() {
        var p = ShelfPlace(level = 1); val met = mutableListOf<String>()
        repeat(4) { n -> val s = shelf.next(p)!!; met += s.id; p = shelf.after(p, s, two, false, day + n) }
        assertEquals(4, met.toSet().size)
        val again = shelf.next(p)!!; assertEquals("the one read longest ago", met[0], again.id)
        val soon = shelf.after(p, again, yes, false, 2 * day); assertEquals(1, soon.level); assertEquals("not counted twice", p.answers, soon.answers)
        assertEquals(2, shelf.after(p, again, yes, false, 9 * day).level)
    }

    @Test fun moreOfWhatGoesWrong() {
        fun a(k: ReadingAsk, right: Int, asked: Int) = List(asked) { ReadingAnswer(k, it < right, 1L) }
        val p = ShelfPlace(level = 3, answers = a(ReadingAsk.FIND, 5, 6) + a(ReadingAsk.WORD, 1, 3) + a(ReadingAsk.ORDER, 0, 2))
        assertEquals("two answers are too few to tell", ReadingAsk.WORD, p.toPractise)
        assertTrue(shelf.next(p)!!.questions.any { it.kind == ReadingAsk.WORD })
        assertNull(ShelfPlace(answers = a(ReadingAsk.FIND, 3, 4)).toPractise)
        assertEquals(5 to 6, p.kinds[ReadingAsk.FIND])
    }

    @Test fun aStoryIsPutInOrder() {
        val with = shelf.stories.filter { it.order.isNotEmpty() }; assertEquals(17, with.size)
        for (s in with) for (n in 1L..30L) { val m = s.mixed(Random(n)); assertEquals(s.order, m.sorted()); assertNotEquals(s.id, s.order, m) }
        assertTrue(shelf.stories.all { it.parts.size == 3 && it.parts == it.parts.distinct().sorted() })
        val s = with[0]; val p = shelf.after(ShelfPlace(), s, yes, false, day); val q = shelf.ordered(p, false, day)
        assertEquals("the level stays", p.level, q.level); assertEquals((p.kinds[ReadingAsk.ORDER] ?: (0 to 0)).let { it.first to it.second + 1 }, q.kinds[ReadingAsk.ORDER])
        assertFalse(shelf.isNew(p, s, 2 * day)); assertTrue(shelf.isNew(p, s, 9 * day)); assertTrue(shelf.isNew(p, with[1], day))
        assertTrue(StoryShelf(shelf.stories + s.copy(id = "x", order = listOf(1, 0, 2)), shelf.review).problems(emptySet(), emptySet()).any { "in order" in it })
    }

    @Test fun theRightAnswerIsNotAlwaysInTheSamePlace() {
        val q = shelf.stories[0].questions[0]
        assertEquals(setOf(0, 1, 2), (0L..20L).map { q.options(Random(it)).indexOf(q.right) }.toSet())
    }
}
