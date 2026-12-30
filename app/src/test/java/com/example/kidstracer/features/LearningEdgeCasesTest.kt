package com.example.kidstracer.features

import com.example.kidstracer.features.learning.ContentReview
import com.example.kidstracer.features.learning.LadderBook
import com.example.kidstracer.features.learning.LadderPlace
import com.example.kidstracer.features.learning.MonthPage
import com.example.kidstracer.features.learning.Reach
import com.example.kidstracer.features.learning.SentenceBuilder
import com.example.kidstracer.features.learning.SentencePlace
import com.example.kidstracer.features.learning.Sorting
import com.example.kidstracer.features.learning.SortingQuestions
import com.example.kidstracer.features.learning.StepKind
import com.example.kidstracer.features.learning.Mastery
import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.learning.LessonOutcome
import com.example.kidstracer.features.learning.WordLadder
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LearningEdgeCasesTest {
    private class Store : KeyValueStore {
        val values = mutableMapOf<String, Any>()
        override fun getString(key: String) = values[key] as String?
        override fun putString(key: String, value: String) { values[key] = value }
        override fun getInt(key: String, default: Int) = values[key] as? Int ?: default
        override fun putInt(key: String, value: Int) { values[key] = value }
        override fun getLong(key: String, default: Long) = values[key] as? Long ?: default
        override fun putLong(key: String, value: Long) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
    }

    @Test fun sortingReturnsNoQuestionForANonSortingLessonStep() {
        val malformed = Sorting(ask = "", odd = "", groups = emptyList())

        assertNull(SortingQuestions.ask(StepKind.MEET, malformed, Random(0)))
    }

    @Test fun sentenceLevelSelectionClampsBothExtremeValues() {
        val builder = SentenceBuilder(
            levels = List(4) { listOf("A cat is wet.") },
            review = ContentReview.REVIEWED,
        )

        assertEquals(1, builder.levelOf(SentencePlace(Int.MIN_VALUE)))
        assertEquals(4, builder.levelOf(SentencePlace(Int.MAX_VALUE)))
    }

    @Test fun lastCalendarDayWrapsAcrossTheWeekAndKeepsTheMonthWithinSixRows() {
        val page = MonthPage("December", days = 31, first = 6, mark = 31)

        assertEquals("Saturday", page.day(1))
        assertEquals("Monday", page.day(31))
        assertTrue(page.rows <= 6)
        assertEquals(31, page.mark)
    }

    @Test fun openWordRoundAcceptsTheMaximumAndRejectsOversizedOrEmptyAnswers() {
        val store = Store()
        val book = LadderBook(store)

        val ladder = WordLadder(emptyList(), ContentReview.REVIEWED)
        assertEquals(5, ladder.levelOf(LadderPlace(Int.MIN_VALUE, reach = Reach.HARD)))
        assertEquals(6, ladder.levelOf(LadderPlace(Int.MAX_VALUE, reach = Reach.HARD)))
        book.keepOpen("kid", com.example.kidstracer.features.learning.OpenRound(Long.MAX_VALUE, 6, "a".repeat(6)))
        assertEquals(Long.MAX_VALUE, book.open("kid")!!.seed)
        assertNull(book.open("missing"))
        store.putString("word_ladder_open_v1_kid", "1 1 ${"a".repeat(7)}")
        assertNull(book.open("kid"))
        store.putString("word_ladder_open_v1_kid", "1 1")
        assertNull(book.open("kid"))
    }

    @Test fun masterySkipsOneDamagedRecordAndIncludesAnItemDueExactlyNow() {
        val store = Store()
        var now = 10_000L
        val tracker = MasteryTracker(store) { now }
        tracker.apply("kid", LessonOutcome("letter:A", listOf(true), 0, false))
        tracker.apply("kid", LessonOutcome("letter:B", listOf(true), 0, false))
        val rows = JSONArray(store.getString("mastery_v1_kid"))
        store.putString(
            "mastery_v1_kid",
            JSONArray().put(JSONObject().put("box", "damaged")).put(rows.getJSONObject(0)).put(rows.getJSONObject(1)).toString(),
        )
        now += 1L
        tracker.practiseNow("kid", setOf("letter:A"))

        assertEquals(Mastery.PRACTISING, tracker.levelOf("kid", "letter:A"))
        assertEquals(listOf("letter:A"), tracker.due("kid").map { it.itemId })
        assertEquals(setOf("letter:A", "letter:B"), tracker.all("kid").keys)
    }
}
