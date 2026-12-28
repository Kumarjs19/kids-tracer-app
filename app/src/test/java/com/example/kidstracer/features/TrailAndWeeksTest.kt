package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.Record
import com.example.kidstracer.features.progress.WeekByWeek
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class TrailAndWeeksTest {
    private val content = Content.parse(
        listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map { File(it) }.first { it.exists() }.readText()
    )
    private val reading = content.paths.first { it.id == "reading" }
    private fun met(vararg ids: String) = ids.flatMap { content.journey(it)!!.items }.associate { it.id to ItemRecord(it.id, Mastery.PRACTISING, 1, 1, 1, 0, 0, 0, 0, emptyMap()) }
    private fun next(l: List<TrailStop>) = l.filter { it.next }.map { it.journey.id }

    @Test fun theOwlWaitsAtTheFirstStopThatIsNotFinished() {
        assertEquals(listOf("letters_to_reading"), next(Trail.of(content, reading, emptyMap())))
        val after = Trail.of(content, reading, met("letters_to_reading"))
        assertEquals(listOf("listening_games"), next(after)); assertTrue(after[0].finished); assertEquals(reading.journeys, after.map { it.journey.id })
        assertEquals("the starting check counts", listOf("blend_and_read"), next(Trail.of(content, reading, emptyMap(), "blend_and_read")))
        assertEquals("then back to what was skipped", listOf("letters_to_reading"), next(Trail.of(content, reading, met(*reading.journeys.drop(3).toTypedArray()), "blend_and_read")))
        assertTrue("all done", next(Trail.of(content, reading, met(*reading.journeys.toTypedArray()))).isEmpty())
    }

    private val day = 24L * 3600 * 1000
    private fun lesson(t: Long, right: Int = 2, of: Int = 3) = Record(t, "kid", Activity.LESSON, "x", right, of)

    @Test fun weeksEndTodayAndAnEmptyWeekIsShown() {
        val now = 100 * day + 5
        val w = WeekByWeek.of(listOf(lesson(now), lesson(94 * day), lesson(93 * day + day - 1), lesson(80 * day), Record(now, "kid", Activity.QUIZ, "ADD", 1, 1)), listOf(now, 80 * day), now) { 0 }
        assertEquals(listOf(2, 1, 1), w.map { it.lessons }); assertEquals(listOf(1, 0, 1), w.map { it.newThings })
        assertEquals(66, w[0].percent); assertEquals(94, w[0].fromMs / day); assertEquals(100, w[0].toMs / day)
        val gap = WeekByWeek.of(listOf(lesson(now), lesson(now - 15 * day)), emptyList(), now) { 0 }
        assertEquals(listOf(1, 0, 1), gap.map { it.lessons }); assertNull(gap[1].percent)
    }

    @Test fun onlySixWeeksNothingFromTheFutureAndLocalDays() {
        val now = 500 * day
        assertEquals(WeekByWeek.WEEKS, WeekByWeek.of(listOf(lesson(now - 300 * day), lesson(now)), emptyList(), now) { 0 }.size)
        assertTrue(WeekByWeek.of(listOf(lesson(now + 3 * day)), emptyList(), now) { 0 }.isEmpty()); assertTrue(WeekByWeek.of(emptyList(), emptyList(), now) { 0 }.isEmpty())
        val india = 11L * day / 48   // five and a half hours
        val late = 493 * day + 20 * 3600 * 1000L   // already the next day in India
        assertEquals(listOf(0, 1), WeekByWeek.of(listOf(lesson(late)), emptyList(), now) { 0 }.map { it.lessons })
        assertEquals(listOf(1), WeekByWeek.of(listOf(lesson(late)), emptyList(), now) { india }.map { it.lessons })
    }
}
