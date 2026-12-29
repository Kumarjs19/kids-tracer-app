package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CheckUpTest {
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
    private fun known(vararg journeys: String, level: Mastery = Mastery.DEVELOPING) = journeys.flatMap { content.journey(it)!!.items }
        .associate { it.id to ItemRecord(it.id, level, 2, 4, 4, 0, 0, 0, 0, emptyMap()) }

    @Test fun readingIsCheckedOnlyWithWordsAndSentencesNoLessonHas() {
        val items = content.journeys.flatMap { it.items }
        val lessonText = items.map { it.symbol }.toSet()
        val seen = mutableSetOf<String>()
        for (seed in 1L..200L) {
            val qs = CheckUp.questions(content, known("blend_and_read", "first_sentences"), seed)
            assertEquals(setOf(Skill.READING, Skill.SENTENCES), qs.map { it.skill }.toSet()); assertEquals(6, qs.size)
            for (q in qs) {
                assertFalse(q.question.stimulus, q.question.stimulus in lessonText); seen += q.question.stimulus
                assertEquals(q.question.options.size, q.question.options.toSet().size)
                assertTrue("something to practise after a mistake", items.any { it.id == q.itemId })
                if (q.skill == Skill.READING) assertEquals(content.newWords.first { it.symbol == q.question.stimulus }.emoji, q.question.options[q.question.answerIndex])
            }
        }
        assertTrue("${seen.size}", seen.size > 20)
    }

    @Test fun aChildWhoOnlyReadsWordsCanShowItToo() {
        val qs = CheckUp.questions(content, known("blend_and_read"), 5)
        assertEquals(listOf(Skill.READING, Skill.READING, Skill.READING), qs.map { it.skill })
    }

    @Test fun newSentencesUseTaughtWordsAndKeepInAndOnWhereTheyBelong() {
        val old = content.journey("first_sentences")!!
        val all = CheckUp.newSentences(content)
        assertTrue("${all.size}", all.size >= 20); assertTrue(all.none { it.sentence!!.who == "sun" || it.sentence!!.where in listOf("hat", "map", "pig", "dog") }); assertEquals(all.size, all.map { it.id }.toSet().size)
        for (i in all) {
            assertTrue(i.symbol, old.items.any { it.sentence!!.link == i.sentence!!.link && it.sentence!!.where == i.sentence!!.where })
            assertTrue(i.symbol, old.items.none { it.symbol == i.symbol })
        }
        val asLesson = content.copy(journeys = content.journeys.map { if (it.id == old.id) it.copy(items = all) else it }, paths = emptyList())
        assertEquals("they pass the same checks as a lesson", emptyList<String>(), asLesson.problems().filter { "new:" in it })
    }

    @Test fun mathsAsksEachSkillAndNeverTheSameQuestionTwice() {
        for (seed in 1L..200L) {
            val qs = CheckUp.questions(content, known("numbers_to_20", "number_bonds", "adding_and_taking_away", "number_patterns", "number_line"), seed)
            assertEquals(CheckUp.MAX, qs.size)
            assertEquals(qs.size, qs.map { it.question.prompt + it.question.stimulus }.toSet().size)
            assertTrue(qs.groupBy { it.skill }.values.all { it.size <= 3 })
            assertEquals("every skill has a turn before any has two", qs.map { it.skill }.toSet().size, qs.takeWhile { q -> qs.indexOfFirst { it.skill == q.skill } == qs.indexOf(q) }.size)
            assertEquals(qs.map { it.question }, CheckUp.questions(content, known("numbers_to_20", "number_bonds", "adding_and_taking_away", "number_patterns", "number_line"), seed).map { it.question })
        }
    }

    @Test fun onlyWhatWasPractisedIsAsked() {
        assertTrue(CheckUp.questions(content, emptyMap(), 1).isEmpty())
        assertTrue("met once is not enough", CheckUp.questions(content, known("adding_and_taking_away", level = Mastery.PRACTISING), 1).isEmpty())
        assertTrue("two known words may be by heart", CheckUp.questions(content, known("blend_and_read").entries.take(2).associate { it.key to it.value }, 1).isEmpty())
        val r = known("adding_and_taking_away"); val now = 100 * MasteryTracker.DAY_MS
        assertTrue(CheckUp.ready(content, r, 0, now)); assertFalse(CheckUp.ready(content, r, now - 6 * MasteryTracker.DAY_MS, now))
        assertTrue(CheckUp.ready(content, r, now - 7 * MasteryTracker.DAY_MS, now)); assertFalse(CheckUp.ready(content, emptyMap(), 0, now))
    }

    @Test fun aMistakeComesBackForPracticeButNoLevelFalls() {
        val s = Store(); var t = MasteryTracker.DAY_MS
        repeat(3) { t += MasteryTracker.DAY_MS; for (i in content.journey("number_bonds")!!.items) MasteryTracker(s) { t }.apply("kid", LessonOutcome(i.id, listOf(true, true), 0, false)) }
        val before = MasteryTracker(s).all("kid"); assertTrue(MasteryTracker(s) { t }.due("kid").isEmpty())
        val qs = CheckUp.questions(content, before, 3) + CheckUp.questions(content, before, 4)
        val right = qs.indices.map { it != 0 }
        CheckUpBook(s) { t }.finish("kid", qs, right)
        assertEquals(listOf(qs[0].itemId), MasteryTracker(s) { t }.due("kid").map { it.itemId })
        assertEquals(before.mapValues { it.value.level }, MasteryTracker(s).all("kid").mapValues { it.value.level })
        assertEquals(Evidence(qs.size - 1, qs.size, t), CheckUpBook(s).all("kid").getValue(Skill.CALCULATING))
        repeat(10) { t++; CheckUpBook(s) { t }.finish("kid", qs.take(1), listOf(it == 9)) }
        val h = CheckUpBook(s).history("kid").getValue(Skill.CALCULATING)
        assertEquals("the newest are kept, oldest first", CheckUpBook.KEPT, h.size); assertEquals(Evidence(1, 1, t), h.last()); assertEquals(h.sortedBy { it.atMs }, h)
        assertEquals(t, CheckUpBook(s).last("kid")); assertEquals(0L, CheckUpBook(s).last("other"))
    }

    @Test fun aWordFromALessonIsNotNew() {
        val cat = content.journey("blend_and_read")!!.items[0]
        assertTrue(content.copy(newWords = listOf(cat)).problems().any { "not new" in it })
        assertTrue(content.copy(newWords = listOf(content.newWords[0].copy(emoji = cat.emoji))).problems().any { "picture of its own" in it })
        assertTrue(content.copy(newWho = listOf("cow")).problems().any { "cow" in it })
    }
}
