package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Word chains, little words, read-along and today's plan. */
class WordsAndPlanTest {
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
    private val chains = content.journey("word_changes")!!
    private val little = listOf("little_words", "more_little_words").map { content.journey(it)!! }
    private val letters = content.sounds.keys.flatMap { it.toList() }.toSet()

    // ---- word chains ----
    @Test fun oneLetterChangesEachTimeAndTheChoiceIsFair() {
        assertEquals(listOf(null, 1, 0, null), listOf(WordChain.place("cat", "cat"), WordChain.place("bag", "bug"), WordChain.place("cat", "hat"), WordChain.place("cat", "bug")))
        for (i in chains.items) for (seed in 1..30) {
            val c = WordChain.changes(i.chain, letters, Random(seed))
            assertEquals(i.chain.size - 1, c.size)
            for (x in c) {
                assertEquals(x.to.symbol, x.from.symbol.replaceRange(x.place, x.place + 1, x.answer.toString()))
                assertEquals(3, x.tiles.toSet().size); assertTrue(x.answer in x.tiles)
                assertFalse("the old letter is no choice", x.from.symbol[x.place] in x.tiles)
                assertEquals("all vowels or none", 1, x.tiles.map { it in WordChain.VOWELS }.toSet().size)
                assertFalse("c and k sound the same", x.tiles.containsAll(listOf('c', 'k')))
            }
        }
        val parts = chains.items.flatMap { WordChain.changes(it.chain, letters, Random(1)) }.map { it.part }.toSet()
        assertEquals("the change is not always in one place", setOf("start", "middle", "end"), parts)
    }

    @Test fun aChainEndsWithReadingAnEarlierWordOfIt() {
        for (i in chains.items) {
            assertEquals(listOf(StepKind.MEET, StepKind.CHANGE, StepKind.READ), QuestionFactory.lessonSteps(chains, i))
            for (seed in 1..20) {
                val q = QuestionFactory.forStep(StepKind.READ, i, chains.items, Random(seed))!!
                assertEquals(3, q.options.size); assertNotEquals(i.chain.last().symbol, q.stimulus)
                assertEquals(q.stimulus, i.chain.first { it.emoji == q.options[q.answerIndex] }.symbol)
            }
        }
        assertEquals(Skill.BUILDING, Skill.of(StepKind.CHANGE, chains.items[0], false)); assertEquals(Skill.READING, Skill.of(StepKind.READ, chains.items[0], false))
    }

    @Test fun aBrokenChainOrGapIsFound() {
        fun with(j: Journey, i: LearningItem) = content.copy(paths = emptyList(), journeys = content.journeys.takeWhile { it.id != j.id } + j.copy(items = listOf(i))).problems()
        val c = chains.items.first { it.chain.size > 3 }
        assertTrue(with(chains, c.copy(chain = c.chain.take(1) + c.chain.drop(2))).any { "one letter" in it } || c.chain[0].symbol.drop(1) == c.chain[2].symbol.drop(1))
        assertTrue(with(chains, c.copy(chain = c.chain.take(2))).any { "three words" in it })
        val the = little[0].items[0]
        assertTrue(with(little[0], the.copy(gap = Gap("The cat is on the bed.", the.gap!!.wrong))).any { "one gap" in it })
        assertTrue(with(little[0], the.copy(gap = the.gap!!.copy(wrong = listOf("the", "is")))).any { "three different" in it })
        assertTrue(with(little[0], the.copy(gap = Gap("The lion is on ___ bed.", the.gap!!.wrong))).any { "\"lion\"" in it })
    }

    // ---- little words ----
    @Test fun aLittleWordIsHeardFoundTracedAndUsed() {
        assertEquals(15, little.sumOf { it.items.size })
        for (j in little) for (i in j.items) {
            assertEquals(listOf(StepKind.MEET, StepKind.HEAR, StepKind.TRACE, StepKind.GAP), QuestionFactory.lessonSteps(j, i))
            for (seed in 1..20) {
                val h = QuestionFactory.forStep(StepKind.HEAR, i, j.items, Random(seed))!!
                assertEquals(3, h.options.size); assertEquals(i.symbol, h.options[h.answerIndex])
                val g = QuestionFactory.forStep(StepKind.GAP, i, j.items, Random(seed))!!
                assertEquals(i.symbol, g.options[g.answerIndex]); assertFalse("the voice does not give it away", i.gap!!.with(i.symbol) in g.speak)
            }
            assertEquals(Skill.LITTLE_WORDS, Skill.of(StepKind.GAP, i, false)); assertEquals(Skill.LITTLE_WORDS, Skill.of(StepKind.HEAR, i, false))
        }
        assertEquals("She is sad.", little[1].items.first { it.symbol == "she" }.gap!!.with("she"))
        val before = content.paths.first().journeys.takeWhile { it != "first_sentences" }.mapNotNull(content::journey).flatMap { it.items }.map { it.symbol }
        assertTrue("known before the first sentence", before.containsAll(content.journey("first_sentences")!!.littleWords))
    }

    // ---- read-along ----
    @Test fun aSpokenPlaceAndATapFindTheirWord() {
        val l = "The hen is on the bus!"
        assertEquals(listOf("the", "hen", "is", "on", "the", "bus"), ReadAlong.words(l).indices.map { ReadAlong.word(l, it) })
        assertEquals(1, ReadAlong.at(l, 5)); assertEquals("a gap is no word", -1, ReadAlong.at(l, 3)); assertEquals(-1, ReadAlong.at(l, 21))
        assertEquals("some voices count the space", 1, ReadAlong.spoken(l, 3)); assertEquals(5, ReadAlong.spoken(l, 18)); assertEquals(-1, ReadAlong.spoken(l, 21))
        assertEquals("", ReadAlong.word(l, 9)); assertTrue(ReadAlong.words("").isEmpty())
        val hen = content.sounds["hen"]
        assertEquals(listOf(Say.Sound("h"), Say.Sound("e"), Say.Sound("n"), Say.Words("hen")), ReadAlong.script("hen", hen) { true })
        assertEquals("no half sounded words", listOf(Say.Words("hen")), ReadAlong.script("hen", hen) { false })
        assertEquals(listOf(Say.Words("the")), ReadAlong.script("the", null) { true })
    }

    // ---- today's plan ----
    private val day = MasteryTracker.DAY_MS
    private fun rec(id: String, level: Mastery, seen: Long, due: Long) = ItemRecord(id, level, 1, 5, 5, 0, seen, due, 0, emptyMap())
    private fun parts(records: List<ItemRecord>, now: Long = 100, starts: Map<String, String> = emptyMap()) = DayPlans.choose(content, records.associateBy { it.itemId }, now, starts)

    @Test fun aDayIsRememberNewAndGame() {
        val first = parts(emptyList())
        assertEquals(listOf(DayStep.Part.NEW, DayStep.Part.NEW, DayStep.Part.GAME), first.map { it.first })
        assertEquals(listOf("letter:A", "letter:B", "listen:rhyme-1"), first.map { it.second.item.id })
        val later = parts(listOf(rec("letter:A", Mastery.PRACTISING, 5, 50), rec("letter:B", Mastery.PRACTISING, 6, 500)))
        assertEquals(DayStep.Part.values().toList(), later.map { it.first })
        assertEquals(listOf("letter:A", "letter:C", "listen:rhyme-1"), later.map { it.second.item.id }); assertTrue(later[0].second.revision)
        val none = parts(listOf(rec("letter:A", Mastery.MASTERED, 5, 500), rec("letter:B", Mastery.PRACTISING, 6, 500)))
        assertEquals("nothing due: the weakest", "letter:B", none[0].second.item.id)
    }

    @Test fun gamesWaitUntilTheChildIsReadyAndTakeTurns() {
        val games = DayPlans.GAMES.map { content.journey(it)!! }
        val played = games[0].items.mapIndexed { n, i -> rec(i.id, Mastery.MASTERED, 50L + n, 9999) } + rec("letter:A", Mastery.PRACTISING, 5, 9999)   // the weakest, so it is what is remembered
        assertEquals("the one played longest ago", games[0].items[0].id, parts(played).last().second.item.id)
        assertEquals("word_changes", parts(played + games[1].items.map { rec(it.id, Mastery.MASTERED, 60, 9999) } + rec("word:man", Mastery.PRACTISING, 5, 9999)).last().second.journey.id)
        assertEquals("the check went past it", "more_listening", parts(played, starts = mapOf("reading" to "more_words")).last().second.journey.id)
        assertEquals("never the same lesson twice", 3, parts(listOf(rec(games[0].items[0].id, Mastery.PRACTISING, 5, 50))).map { it.second.item.id }.toSet().size)
    }

    @Test fun thePlanStaysTheSameAllDayAndEnds() {
        val s = Store(); var t = 10 * day + 1000
        val plans = DayPlans(s, { t }, { 0L })
        val a = plans.today(content, "ann")
        assertTrue(a.none { it.done }); t += 1000
        MasteryTracker(s, { t }).apply("ann", LessonOutcome(a[0].pick.item.id, listOf(false, true), 0, true)); t += 1000
        val b = plans.today(content, "ann")
        assertEquals(a.map { it.pick.item.id }, b.map { it.pick.item.id }); assertEquals("a mistake still finishes it", listOf(true, false, false), b.map { it.done })
        a.drop(1).forEach { MasteryTracker(s, { t }).apply("ann", LessonOutcome(it.pick.item.id, listOf(true), 0, true)) }
        assertTrue(plans.today(content, "ann").all { it.done })
        t += day
        val c = plans.today(content, "ann")
        assertEquals(DayStep.Part.REMEMBER, c[0].part); assertTrue(c.none { it.done })
        assertNotEquals("each child has their own", c.map { it.pick.item.id }, plans.today(content, "ben").map { it.pick.item.id })
    }

    @Test fun aNewStartingPlaceChangesAPlanNotBegunAndADamagedOneIsMadeAgain() {
        val s = Store(); var t = 10 * day + 1000
        val plans = DayPlans(s, { t }, { 0L })
        plans.today(content, "ann")
        Placement(s).save("ann", "reading", "blend_and_read")
        val moved = plans.today(content, "ann")
        assertEquals("word:cat", moved[0].pick.item.id); t += 1000
        MasteryTracker(s, { t }).apply("ann", LessonOutcome("word:cat", listOf(true), 0, true))
        Placement(s).save("ann", "reading", "more_words")
        assertEquals("begun, so it stays", moved.map { it.pick.item.id }, plans.today(content, "ann").map { it.pick.item.id })
        s.putString("day_plan_v1_ann", "{{ broken"); assertEquals(3, plans.today(content, "ann").size)
        plans.forget("ann"); assertNull(s.getString("day_plan_v1_ann"))
    }
}
