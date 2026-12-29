package com.example.kidstracer.features

import com.example.kidstracer.features.learning.Spot
import com.example.kidstracer.features.learning.WriteOver
import com.example.kidstracer.ui.counted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WriteOverTest {
    private val n = WriteOver.SIZE

    /** A big L, two cells wide: down at the left and then along the bottom. */
    private val rule = WriteOver(n, BooleanArray(n * n) { i -> val x = i % n; val y = i / n; (x in 14..15 && y in 12..35) || (y in 34..35 && x in 14..33) })
    private fun at(x: Float, y: Float) = Spot(x / n, y / n)
    private val down = listOf(at(15f, 12f), at(15f, 35f))
    private val along = listOf(at(15f, 35f), at(34f, 35f))

    @Test fun writingOverTheWholeLetterCounts() {
        assertTrue("in one go", rule.done(listOf(down + along)))
        assertTrue("in two strokes, in any order and direction", rule.done(listOf(along.reversed(), down)))
        assertTrue("a little beside the line", rule.done(listOf((down + along).map { Spot(it.x + 1.5f / n, it.y - 1.5f / n) })))
    }

    @Test fun marksBesideTheLetterDoNotCount() {
        assertFalse("nothing", rule.done(emptyList()))
        assertFalse("a mark elsewhere", rule.done(listOf(listOf(at(5f, 43f), at(16f, 44f)))))
        assertFalse("half the letter", rule.done(listOf(down)))
        assertFalse("outside the paper", rule.done(listOf(listOf(Spot(-0.5f, 2f), Spot(-0.4f, 2f)))))
    }

    @Test fun scribblingOverThePageDoesNotCount() {
        val scribble = (0 until n step 3).flatMap { y -> listOf(at(0f, y.toFloat()), at(n - 1f, y.toFloat())) }
        assertFalse(rule.done(listOf(scribble)))
    }

    @Test fun oneThingIsNotWrittenAsMany() {
        assertEquals("1 day", counted(1, "day")); assertEquals("0 days", counted(0, "day")); assertEquals("3 days", counted(3, "day"))
    }
}
