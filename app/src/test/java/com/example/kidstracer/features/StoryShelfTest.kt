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

    @Test fun aSentenceIsBuiltFromItsWords() {
        val b = SentenceBuilder.parse(asset("sentences.json"))
        val items = content.journeys.flatMap { it.items }; val said = Regex("[a-z]+")
        val taught = shelf.stories.flatMap { it.lines }.flatMap { l -> said.findAll(l.lowercase()).map { it.value }.toList() }.toSet() + items.filter { it.blend.isNotEmpty() }.map { it.symbol }
        assertEquals(emptyList<String>(), b.problems(taught)); assertEquals(ContentReview.DRAFT, b.review)
        assertEquals("every one has its picture", emptyList<String>(), b.levels.flatten().filter { StoryArt.of(listOf(it)).first() == null })
        for (n in 1..b.levels.size) for (seed in 1L..40L) for (t in b.tasks(SentencePlace(n), seed, 1)) {
            assertEquals(t.words.sorted(), t.tiles.sorted()); assertNotEquals(t.words, t.tiles); assertNotNull(t.hint(t.tiles.indices.toList()))
        }
        val t = SentenceTask("The dog is on the bed.", listOf("the", "dog", "bed.", "The", "is", "on"))
        assertNull(t.hint(listOf(3, 1, 4, 5, 0, 2))); assertTrue("big letter" in t.hint(listOf(0, 1, 4, 5, 3, 2))!!); assertTrue("full stop" in t.hint(listOf(3, 2, 4, 5, 0, 1))!!)
        assertTrue("first 2 words" in t.hint(listOf(3, 1, 5, 4, 0, 2))!!); assertEquals(2, t.rightSoFar(listOf(3, 1, 5, 4, 0, 2)))
        assertNull("two equal words", SentenceTask("the cat the dog.", listOf("the", "dog.", "cat", "the")).hint(listOf(3, 2, 0, 1)))
        var p = SentencePlace(); val first = b.tasks(p, 1, 1); p = b.after(p, first, listOf(true, true, false, true), 1); assertEquals(2, p.level); assertEquals(3, p.alone)
        p = b.after(p, b.tasks(p, 2, 1), listOf(false, false, true, false), 1); assertEquals(1, p.level); assertTrue("new ones first", b.tasks(p, 3, 1).none { it.text in p.built })
        assertEquals(1, b.after(SentencePlace(1), first, List(4) { false }, 1).level); assertEquals(4, b.after(SentencePlace(4), first, List(4) { true }, 1).level)
    }

    @Test fun aSentenceComesBackAfterSomeDays() {
        val b = SentenceBuilder.parse(asset("sentences.json"))
        val first = b.tasks(SentencePlace(), 1, 10); val names = first.map { it.text }
        val p = b.after(SentencePlace(), first, listOf(true, true, false, true), 10)
        assertEquals(emptyList<String>(), p.due(10)); assertEquals("the hard one is due the next day", listOf(names[2]), p.due(11)); assertEquals(names.toSet(), p.due(13).toSet())
        assertTrue("not in the same hour", b.tasks(p, 2, 10).none { it.text in names })
        val later = b.tasks(p, 2, 13).map { it.text }; assertEquals("two old ones and two new ones", 2, later.count { it in names }); assertEquals("the hard one first", names[2], later[0])
        fun again(p: SentencePlace, ok: Boolean, day: Int) = b.after(p, first, List(4) { ok }, day).back.getValue(names[0]).day - day
        assertEquals("longer each time", 7, again(p, true, 13)); assertEquals("too early to count", 3, again(p, true, 11)); assertEquals(1, again(p, false, 13))
        assertEquals(listOf(3, 7, 21, 60, 60), generateSequence(SentencePlace() to 0) { (q, day) -> b.after(q, first, yes4, day).let { it to it.dayOf(names[0]) } }.map { it.second }.take(6).toList().zipWithNext { x, y -> y - x })
        val many = SentencePlace(1, b.levels[0].associateWith { true } + (names[1] to false), mapOf(names[1] to Comeback(20, 0)))
        assertEquals("a hard one does not wait behind older ones", names[1], b.tasks(many, 1, 20)[0].text)
        // One slip in a round of mostly easier sentences does not lead up.
        val own = b.levels[1].take(2) + names.take(2); val mixed = own.map { SentenceTask(it, it.split(' ')) }
        assertEquals(2, b.after(p, mixed, listOf(false, true, true, true), 13).level); assertEquals(3, b.after(p, mixed, yes4, 13).level)
        // Saved before the app kept days, and a level with nothing new left.
        val old = SentencePlace(1, b.levels[0].associateWith { true }); assertEquals(b.levels[0].size, old.due(1).size); assertEquals(4, b.tasks(old, 1, 1).size)
        val fresh = SentencePlace(1, b.levels[0].associateWith { it != b.levels[0][0] }, b.levels[0].associateWith { Comeback(50, 1) })
        assertTrue("a hard one from a moment ago comes last", (1L..20L).all { n -> b.tasks(fresh, n, 49).let { l -> l.size == 4 && l.none { it.text == b.levels[0][0] } } })
    }

    private val yes4 = List(4) { true }

    @Test fun aLineProvesTheAnswer() {
        val s = shelf.stories[0]; val p = shelf.after(ShelfPlace(), s, yes, false, day); val q = shelf.proved(p, true, day)
        assertEquals(p.level, q.level); assertEquals(1 to 1, q.kinds[ReadingAsk.PROVE])
        assertTrue(StoryShelf(shelf.stories + s.copy(id = "x", questions = s.questions.map { it.copy(prove = false) }), shelf.review).problems(emptySet(), emptySet()).any { "line the child finds" in it })
    }

    @Test fun theOwlHearsWhichWordsWereRead() {
        val line = "The cap is in the sun."
        fun h(vararg heard: String) = ReadCoach.listen(line, heard.toList())
        assertTrue(h("the cap is in the sun")!!.all); assertTrue("same sound", h("the cap is in the son")!!.all); assertTrue("one of the other guesses", h("the gap is fun", "The cap is in the sun")!!.all)
        assertTrue("little words are often left out", h("cap in sun")!!.all); assertTrue("a word twice, and one too many", h("um the the cap cap is in the sun yes")!!.all)
        assertEquals(listOf(1), h("the cat is in the sun")!!.again); assertEquals("not in this order", 1, h("sun cap")!!.again.count { it in listOf(1, 5) })
        assertNull("something else", h("hello Tutu")); assertNull(h()); assertNull("only little words", h("it is in the"))
        assertTrue(ReadCoach.listen("The cub can not nap.", listOf("the cub cannot nap"))!!.all); assertTrue(ReadCoach.listen("The cub can not nap.", listOf("the cub can't nap"))!!.all)
        assertTrue("half the line, and then the other half", h("in the sun")!!.with(h("the cap is")).all)
        assertTrue("“Read now”" in ReadCoach.silent(6)); assertTrue("“Next line”" in ReadCoach.silent(12)); assertTrue((0..14).none { "Say it" in ReadCoach.silent(it) || "Speak now" in ReadCoach.silent(it) || "your answer" in ReadCoach.silent(it) })
        assertEquals("a short word must be the word itself", listOf(4), ReadCoach.listen("The man has a hat.", listOf("the man has a hot"))!!.again)
        for (s in shelf.stories) for (l in s.lines) { assertTrue(l, ReadCoach.listen(l, listOf(l.lowercase()))!!.all); assertEquals(l.split(' ').size, ReadAlong.words(l).size) }
        val part = h("the cat is in the sun"); assertTrue("“cap”" in ReadCoach.reply(line, part, 1)); assertFalse("never wrong", listOf("wrong", "mistake").any { it in ReadCoach.reply(line, part, 1) + ReadCoach.reply(line, null, 1) })
    }

    @Test fun aLineIsReadInGroupsOfWords() {
        assertEquals(listOf("My cat can nap", "in the sun."), shelf.stories.flatMap { it.aloud }.first { it[0].startsWith("My cat can nap") })
        val s = shelf.stories[0]
        fun wrong(aloud: List<List<String>>) = StoryShelf(shelf.stories + s.copy(id = "x", aloud = aloud), shelf.review).problems(emptySet(), emptySet())
        assertTrue(wrong(s.aloud.drop(1)).any { "not the words of the story" in it }); assertTrue(wrong(s.lines.map { it.split(' ') }).any { "too short" in it })
        assertTrue(shelf.stories.flatMap { it.lines.zip(it.aloud) }.filter { (l, _) -> l.split(' ').size >= 7 }.all { (_, g) -> g.size > 1 })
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
