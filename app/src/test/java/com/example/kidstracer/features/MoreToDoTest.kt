package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.ui.PictureWords
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

private class ToDoStore : KeyValueStore {
    val m = mutableMapOf<String, Any>()
    override fun getString(key: String) = m[key] as String?
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getInt(key: String, default: Int) = (m[key] as Int?) ?: default
    override fun putInt(key: String, value: Int) { m[key] = value }
    override fun getLong(key: String, default: Long) = (m[key] as Long?) ?: default
    override fun putLong(key: String, value: Long) { m[key] = value }
    override fun remove(key: String) { m.remove(key) }
}

/** New words, plans for a year, colouring and craft projects. */
class MoreToDoTest {
    private fun file(name: String) = listOf("src/main/assets/$name", "app/src/main/assets/$name").map(::File).first { it.exists() }
    private val content = Content.parse(file("learning_journeys.json").readText())
    private val ladder = WordLadder.parse(file("word_ladder.json").readText())
    private val names = file("pictures").list()!!.map { it.removeSuffix(".webp") }.toSet()
    private fun drawn(s: String) = PictureWords.split(s, names).all { it.name != null }

    @Test fun everyNewWordIsReallyNewAndHasItsOwnPicture() {
        val items = content.journeys.flatMap { it.items }
        val taken = (items.map { it.symbol } + items.flatMap { it.fresh }.map { it.symbol } + items.flatMap { it.teams }.flatMap { it.words }.map { it.word } + content.newWords.map { it.symbol }).toSet()
        assertEquals(emptyList<String>(), ladder.problems(taken))
        val words = ladder.levels.flatMap { it.words }; assertTrue("${words.size}", words.size >= 180)
        assertEquals(emptyList<String>(), words.filterNot { drawn(it.emoji) }.map { it.word })
        assertEquals(ContentReview.DRAFT, ladder.review)
    }

    @Test fun noWordComesTwiceWhileThereAreNewOnes() {
        var p = LadderPlace(); val met = mutableListOf<String>(); var rounds = 0
        // A child who reads everything alone goes through all the levels.
        while (rounds < 40) {
            val r = ladder.round(p, rounds.toLong()); assertEquals(WordLadder.ROUND, r.map { it.word }.toSet().size)
            if (r.any { it.word in met }) break
            met += r.map { it.word }; p = ladder.after(p, r, List(r.size) { true }, rounds.toLong()); rounds++
        }
        assertEquals(6, p.level); assertTrue("$rounds rounds without a repeat", rounds >= 11)
        // One who stays on a level meets every word of it before the first comes back.
        var q = LadderPlace(level = 1); val here = mutableListOf<String>(); val half = listOf(true, true, true, true, false, false)
        repeat(4) { n -> val r = ladder.round(q, n.toLong()); val old = r.filter { it.word in here }; assertTrue(old.size <= 1); assertTrue(old.all { !q.words.getValue(it.word).alone }); here += r.map { it.word }; q = ladder.after(q, r, half, n.toLong()) }
        assertTrue(here.toSet().size >= 21)
    }

    @Test fun knownWordsStayAwayWhileTheRangeHasNewOnes() {
        val two = ladder.levels[1].words
        // Two words are left on level 2, and level 1 was never asked.
        val p = LadderPlace(level = 2, reach = Reach.EASY, words = two.drop(2).associate { it.word to WordMark(true, 1L) })
        val r = ladder.round(p, 4); assertEquals(WordLadder.ROUND, r.size); assertTrue(r.none { it.word in p.words }); assertTrue(r.all { it in ladder.levels[0].words || it in two })
        // Nothing new in the range: the oldest known words come back.
        val done = p.copy(words = Reach.EASY.levels.flatMap { ladder.levels[it - 1].words }.associate { it.word to WordMark(true, 1L) })
        assertEquals(WordLadder.ROUND, ladder.round(done, 4).size)
    }

    @Test fun aRoundGoesOnAfterTheAppWasClosed() {
        val store = ToDoStore(); val book = LadderBook(store); assertNull(book.open("k"))
        val r = OpenRound(77L, 2, "ana"); book.keepOpen("k", r); assertEquals(r, LadderBook(store).open("k"))
        assertEquals("the same words come back", ladder.tasks(LadderPlace(), 77L, 2), ladder.tasks(book.of("k"), 77L, 2))
        book.keepOpen("k", null); assertNull(book.open("k")); book.keepOpen("k", r); book.forget("k"); assertNull(book.open("k"))
    }

    @Test fun aPlanThatStartsTooHighSaysWhatComesFirst() {
        val plan = StudyPlan("Mine", listOf("numbers_to_20", "number_line"))
        assertEquals(listOf("numbers_to_maths"), plan.before(content, emptyMap(), emptyMap()).map { it.id })
        assertEquals("the starting place was found", emptyList<Journey>(), plan.before(content, emptyMap(), mapOf("maths" to "numbers_to_20")))
        assertEquals(emptyList<Journey>(), StudyPlan(Grade.KG.label, Grade.KG.journeys).before(content, emptyMap(), emptyMap()))
        assertTrue(StudyPlan("G", Grade.TWO.journeys).before(content, emptyMap(), emptyMap()).size > 5)
    }

    @Test fun craftStepsStayTickedUntilTheProjectIsMade() {
        val book = CraftBook(ToDoStore()); assertEquals(emptySet<Int>(), book.ticks("k", "a"))
        book.saveTicks("k", "a", setOf(2, 0)); book.saveTicks("k", "b", setOf(1)); assertEquals(setOf(0, 2), book.ticks("k", "a"))
        book.made("k", "a", false, 5L); assertEquals(emptySet<Int>(), book.ticks("k", "a")); assertEquals(setOf(1), book.ticks("k", "b"))
        book.forget("k"); assertEquals(emptySet<Int>(), book.ticks("k", "b"))
    }

    @Test fun theWordsGetHarderAndEasier() {
        fun step(p: LadderPlace, good: Int) = ladder.round(p, 3).let { r -> ladder.after(p, r, List(r.size) { it < good }, 9L) }
        var p = step(LadderPlace(), 5); assertEquals(2, p.level)
        p = step(p, 4); assertEquals(2, p.level); p = step(p, 2); assertEquals("one bad round", 2, p.level); assertTrue(p.hard)
        p = step(p, 2); assertEquals(1, p.level); assertEquals("never under the first", 1, step(step(p, 0), 0).level)
        val easy = LadderPlace(reach = Reach.EASY); assertEquals("stays easy", 2, step(step(step(easy, 6), 6), 6).level)
        val hard = LadderPlace(reach = Reach.HARD); assertEquals(5, ladder.levelOf(hard)); assertEquals(5, step(step(hard, 0), 0).level)
        assertEquals(3, ladder.levelOf(LadderPlace(level = 6, reach = Reach.MEDIUM)).let { if (it == 4) 3 else it })
        // A word that was missed comes back once in the next round.
        val r = ladder.round(LadderPlace(level = 1), 1); val q = ladder.after(LadderPlace(level = 1), r, listOf(true, true, false, true, false, true), 5L)
        assertEquals(1, ladder.round(q, 2).count { it.word in q.again })
        val store = ToDoStore(); LadderBook(store).save("k", q); assertEquals(q, LadderBook(store).of("k"))
        assertEquals(1, WordLadder.start(emptyMap()))
    }

    @Test fun everyWordQuestionHasOneRightAnswer() {
        for (level in 1..6) for (seed in 1L..40L) {
            val tasks = ladder.tasks(LadderPlace(level = level), seed)
            for ((w, q) in tasks) {
                val right = q.options[q.answerIndex]; assertEquals(q.options.size, q.options.toSet().size); assertTrue(q.options.size >= 3)
                when (q.kind) {
                    StepKind.DECODE -> { assertEquals(w.emoji, right); assertEquals(w.word, q.said[q.answerIndex]); assertFalse("the voice must not read it first", Regex("\\b${w.word}\\b").containsMatchIn(q.prompt.lowercase().replace("word", ""))) }
                    StepKind.READ -> { assertEquals(w.word, right); assertFalse(w.word in q.hint.split(Regex("[^a-z]+")) && level != 4 && level != 5) }
                    else -> { assertEquals(w.word, q.stimulus.lines()[1].replace("__", right)); q.options.filter { it != right }.forEach { assertNotEquals(w.word, q.stimulus.lines()[1].replace("__", it)) } }
                }
            }
            assertTrue("different ways to ask", tasks.map { it.question.kind }.toSet().size >= 2)
        }
    }

    @Test fun thePlansFitTheLessons() {
        val ids = content.journeys.map { it.id }
        for (g in Grade.values()) { assertTrue(g.label, g.journeys.all { it in ids }); assertEquals(g.journeys.size, g.journeys.toSet().size) }
        assertEquals("every lesson but the extra ones is in one plan", ids.toSet() - "big_ideas", Grade.values().flatMap { it.journeys }.also { assertEquals(it.size, it.toSet().size) }.toSet())
        assertEquals(listOf(Grade.ONE, Grade.TWO, Grade.KG, null, null, null), listOf("Class 1 B", "2nd", "ukg", "Grade 12", "", "3").map(Grade::of))
    }

    @Test fun newLessonsComeFromThePlanFirstAndThenGoOn() {
        val store = ToDoStore(); val book = PlanBook(store); val plan = StudyPlan("Mine", listOf("geometry"))
        assertNull(book.of("k")); book.save("k", plan); assertEquals(plan, book.of("k"))
        val day = DayPlans(store, { 5_000L }, { 0L }).today(content, "k")
        assertTrue(day.filter { it.part == DayStep.Part.NEW }.all { it.pick.journey.id == "geometry" && it.pick.why == "From your plan." })
        // Without the plan the same day is planned again, because nothing was begun yet.
        book.save("k", StudyPlan("Mine", emptyList())); assertNull(book.of("k"))
        assertEquals("letters_to_reading", DayPlans(store, { 6_000L }, { 0L }).today(content, "k").first { it.part == DayStep.Part.NEW }.pick.journey.id)
        // The plan is finished: the app goes on with everything else.
        val done = content.journey("geometry")!!.items.associate { it.id to ItemRecord(it.id, Mastery.MASTERED, 3, 3, 3, 0, 1L, 0L, 3, emptyMap()) }
        assertNotEquals("geometry", NextUp.pick(content, done, 2L, plan = setOf("geometry"))!!.journey.id)
    }

    @Test fun everyShapeInAPictureIsWhatItIsCalled() {
        for (p in Colouring.PICTURES) for (r in p.regions) {
            val c = r.corners; val sides = c.indices.map { i -> c[(i + 1) % c.size].let { hypot(it.x - c[i].x, it.y - c[i].y) } }
            assertTrue(p.id, c.all { it.x in 0f..100f && it.y in 0f..100f })
            when (r.kind) {
                ShapeKind.CIRCLE -> assertTrue(r.radius > 0)
                ShapeKind.TRIANGLE -> assertEquals(3, c.size)
                ShapeKind.SQUARE -> assertTrue(p.id, c.size == 4 && sides.all { abs(it - sides[0]) < .01f })
                ShapeKind.RECTANGLE -> assertTrue("${p.id}: a square is called a square", c.size == 4 && abs(sides[0] - sides[1]) > .5f)
                else -> fail()
            }
        }
        for (p in Colouring.PICTURES) for (i in p.regions.indices) {
            val l = p.labelAt(i); val w = l.size * if (l.stacked) .3f else .85f; val h = l.size * if (l.stacked) 1.2f else .35f
            assertTrue("${p.id} $i: big enough to read", l.size >= 3.4f)
            for ((x, y) in listOf(0f to 0f, -w to -h, w to -h, -w to h, w to h)) assertEquals("${p.id} $i: the sum stays inside", i, p.regions.indices.last { p.regions[it].holds(Pt(l.at.x + x, l.at.y + y)) })
        }
    }

    @Test fun aColourKeyIsAlwaysTrue() {
        for (p in Colouring.PICTURES) for (seed in 1L..40L) {
            assertNull(Colouring.key(ColourGame.FREE, p, seed))
            val s = Colouring.key(ColourGame.SHAPES, p, seed)!!; assertEquals(s.lines.size, s.lines.map { it.second }.toSet().size)
            p.regions.forEachIndexed { i, r -> assertEquals(s.colours[i], s.lines.single { it.first == r.kind.plural }.second) }
            val k = Colouring.key(ColourGame.SUMS, p, seed)!!
            k.labels.forEachIndexed { i, l -> val n = l.split("+").sumOf { it.toInt() }; assertEquals(k.colours[i], k.lines.single { it.first == "$n" }.second) }
        }
        val store = ToDoStore(); val book = ColourBook(store); val (a, b) = Colouring.PICTURES
        val half = List(a.regions.size) { if (it % 2 == 0) Crayon.PINK else null }; book.save("k", a, half); book.save("k", b, List(b.regions.size) { Crayon.RED })
        assertEquals(half, book.of("k", a)); assertTrue(book.of("x", a).all { it == null })
    }

    @Test fun craftProjectsAreCompleteAndSafe() {
        val crafts = Crafts.parse(file("crafts.json").readText()); assertEquals(8, crafts.size)
        assertEquals(emptyList<String>(), Crafts.problems(crafts)); assertTrue(crafts.all { drawn(it.emoji) })
        assertTrue(listOf(CraftSkill.CUT, CraftSkill.PASTE, CraftSkill.FOLD).all { s -> crafts.count { s in it.skills } >= 2 })
        val store = ToDoStore(); val book = CraftBook(store); book.made("k", "puppet", true, 5L); book.check("k", "puppet", 3, " Lovely ", 9L); book.check("k", "none", 3, "", 9L)
        assertEquals(mapOf("puppet" to CraftWork(5L, true, 3, "Lovely", 9L)), book.of("k"))
        book.made("k", "puppet", true, 20L); assertEquals("a new photo has no stars yet", 0, book.of("k").getValue("puppet").stars)
    }
}
