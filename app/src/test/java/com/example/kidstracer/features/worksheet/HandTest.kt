package com.example.kidstracer.features.worksheet

import com.example.kidstracer.features.worksheet.engine.Hand
import com.example.kidstracer.features.worksheet.engine.HandAct
import com.example.kidstracer.features.worksheet.engine.HandAct.*
import com.example.kidstracer.features.worksheet.engine.Touch
import org.junit.Assert.*
import org.junit.Test

class HandTest {
    private val hand = Hand(10f)
    private val all = mutableListOf<HandAct>()
    private fun at(ms: Long, vararg t: Touch) = hand.on(ms, t.toList()).also { all += it }
    private fun f(id: Long, x: Float, y: Float = 0f) = Touch(id, x, y)
    private val palm = f(9, 300f, 300f)
    private fun strokes() = all.count { it is Start } to all.count { it == End }

    @Test fun aFingerWritesFromWhereItLanded() {
        at(0, f(1, 0f)); assertTrue(at(10, f(1, 6f)).isEmpty()); assertEquals(listOf(Start(0f, 0f), Draw(20f, 0f)), at(20, f(1, 20f))); assertEquals(listOf(Draw(30f, 0f)), at(30, f(1, 30f))); assertEquals(listOf(End), at(40))
    }

    @Test fun aHandThatLiesThereFirstDoesNotStopTheWriting() {
        at(0, palm); at(400, palm, f(1, 0f)); at(420, palm, f(1, 20f)); at(440, palm.copy(x = 308f), f(1, 40f)); at(460, palm)
        // The hand slides a little further and the next stroke comes.
        at(500, palm.copy(x = 340f)); at(700, palm.copy(x = 340f), f(2, 5f)); at(720, palm.copy(x = 345f), f(2, 25f)); at(740, palm.copy(x = 345f)); at(800)
        assertEquals(2 to 2, strokes()); assertFalse(Pinch in all); assertFalse(Cancel in all)
        assertTrue("nothing is drawn where the hand lies", all.none { it is Draw && it.x > 100 || it is Start && it.x > 100 })
    }

    @Test fun aHandThatComesDownDuringAStrokeIsIgnored() {
        at(0, f(1, 0f)); at(20, f(1, 20f)); at(400, f(1, 60f)); at(420, f(1, 62f), palm); at(440, f(1, 80f), palm.copy(x = 330f)); at(460, palm); at(480)
        assertEquals(1 to 1, strokes()); assertFalse(Cancel in all); assertEquals(Draw(80f, 0f), all.last { it is Draw })
    }

    @Test fun twoFingersZoomAndLeaveNoMark() {
        at(0, f(1, 0f)); at(20, f(1, 0f), f(2, 100f)); at(40, f(1, -10f), f(2, 110f)); assertEquals(listOf(Pinch), at(60, f(1, -20f), f(2, 120f)))
        assertTrue("the finger that is left does not start to draw", at(80, f(1, -60f)).isEmpty()); at(100)
        assertEquals(0 to 0, strokes())
        // The first finger moved a moment too early.
        at(1000, f(3, 0f)); at(1020, f(3, 15f)); assertEquals(listOf(Cancel), at(1050, f(3, 16f), f(4, 100f))); assertEquals(listOf(Pinch), at(1070, f(3, 10f), f(4, 120f))); at(1100)
    }

    @Test fun aPenWritesWhateverTheHandDoes() {
        val pen = Touch(5, 0f, 0f, pen = true)
        at(0, palm); at(30, palm, f(8, 320f, 310f)); at(50, palm, pen); at(60, palm.copy(x = 304f), pen.copy(x = 20f)); at(70, palm.copy(x = 360f), f(7, 310f), pen.copy(x = 40f)); at(80, palm)
        assertEquals(1 to 1, strokes()); assertFalse(Pinch in all); assertFalse(Cancel in all)
    }

    @Test fun twoQuickTapsFitThePage() {
        at(0, f(1, 50f)); at(80); at(200, f(2, 52f)); assertEquals(listOf(DoubleTap), at(260)); at(300, f(3, 50f)); assertTrue(at(350).isEmpty())
        at(2000, f(4, 0f)); at(2050); at(2100, f(5, 200f)); assertTrue("two places are not a double tap", at(2150).isEmpty()); assertTrue(at(2160).isEmpty())
    }
}
