package com.example.kidstracer.features

import com.example.kidstracer.features.sketch.Sketch
import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.engine.AssignmentParser
import com.example.kidstracer.features.worksheet.engine.ViewState
import com.example.kidstracer.features.worksheet.engine.ViewTransform as VT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomPanTest {
    // A 100x100 content shown at scale 4 (fit) in a 400x400 view.
    private val w = 400f; private val h = 400f; private val cw = 100f; private val ch = 100f; private val fit = 4f
    private fun pinch(v: ViewState, cx: Float, cy: Float, dx: Float = 0f, dy: Float = 0f, z: Float = 1f, max: Float = 3f) =
        VT.pinch(v, w, h, cw, ch, fit, cx, cy, dx, dy, z, maxZoom = max)

    @Test fun zoomKeepsThePointUnderTheFingersStill() {
        val v0 = ViewState.FIT
        val before = VT.toContent(v0, w, h, cw, ch, fit, 300f, 120f)
        val v1 = pinch(v0, 300f, 120f, z = 2f)
        val after = VT.toContent(v1, w, h, cw, ch, fit, 300f, 120f)
        assertEquals(before.first, after.first, 0.01f); assertEquals(before.second, after.second, 0.01f)
        assertEquals(2f, v1.zoom, 0.001f)
    }

    @Test fun zoomIsLimitedAndNeverGoesBelowFit() {
        assertEquals(3f, pinch(ViewState.FIT, 200f, 200f, z = 10f).zoom, 0.001f)
        assertEquals(1f, pinch(ViewState(2f), 200f, 200f, z = 0.1f).zoom, 0.001f)
        assertEquals(5f, pinch(ViewState.FIT, 200f, 200f, z = 10f, max = 5f).zoom, 0.001f)
    }

    @Test fun panCannotLoseTheContent() {
        val zoomed = pinch(ViewState.FIT, 200f, 200f, z = 2f)
        val dragged = pinch(zoomed, 200f, 200f, dx = 5000f, dy = 5000f)
        assertEquals(0f, VT.originX(dragged, w, cw, fit), 0.001f)   // left edge stops at the view's left edge
        val other = pinch(zoomed, 200f, 200f, dx = -5000f, dy = -5000f)
        assertEquals(w - cw * fit * 2f, VT.originX(other, w, cw, fit), 0.001f)
    }

    @Test fun contentSmallerThanTheViewIsCentred() {
        assertEquals(50f, VT.clampPan(999f, 300f, 200f), 0.001f)
    }

    @Test fun fingerPositionsMapToTheSameContentPointAfterZoomAndPan() {
        // Round trip: content point -> screen -> content point, at several zooms and pans.
        var v = ViewState.FIT
        for (z in listOf(1.5f, 2f, 0.9f)) {
            v = pinch(v, 180f, 220f, dx = 7f, dy = -4f, z = z)
            val s = fit * v.zoom
            val px = 37f; val py = 61f
            val sx = VT.originX(v, w, cw, fit) + px * s; val sy = VT.originY(v, h, ch, fit) + py * s
            val back = VT.toContent(v, w, h, cw, ch, fit, sx, sy)
            assertEquals(px, back.first, 0.01f); assertEquals(py, back.second, 0.01f)
        }
    }

    @Test fun cancelledStrokeIsNotKeptAndDoesNotTouchUndo() {
        val sk = Sketch()
        sk.beginStroke(0f, 0f, 1L, 2f); sk.extend(5f, 5f); sk.endStroke()
        assertEquals(1, sk.strokes.size)
        sk.beginStroke(10f, 10f, 1L, 2f); sk.extend(20f, 20f)
        sk.cancelStroke(); sk.endStroke()               // a pinch cancels, the later end must be harmless
        assertEquals(1, sk.strokes.size)
        assertTrue(sk.liveStroke.isEmpty())
        assertTrue(sk.undo()); assertEquals(0, sk.strokes.size)   // undo removes the real stroke, not a phantom
        assertFalse(sk.canUndo)
    }

    @Test fun pickingCursiveLettersKeepsOnlyTheChosenOnes() {
        val r = AssignmentParser.parse("#cursive:aeiou")
        assertEquals(5, r.items.size)
        assertEquals(listOf('a', 'e', 'i', 'o', 'u'), r.items.map { CursiveGlyphs.plain(it[0]) })
        assertTrue(r.items.all { CursiveGlyphs.isCursive(it[0]) })
        assertEquals(listOf('A', 'b', 'C'), AssignmentParser.parse("#cursive:AbC").items.map { CursiveGlyphs.plain(it[0]) })
        assertEquals(6, AssignmentParser.parse("#cursive:a-f").items.size)
        assertEquals(26 + 3, AssignmentParser.parse("#cursive-caps #cursive:abc").items.size)
    }

    @Test fun badCursivePicksAreReportedNotDropped() {
        assertTrue(AssignmentParser.parse("#cursive:a1").warnings.any { it.contains("'1'") })
        assertTrue(AssignmentParser.parse("#cursive:f-a").warnings.any { it.contains("backwards") })
        assertTrue(AssignmentParser.parse("#cursive:a-F").warnings.any { it.contains("two capitals or two small") })
        assertTrue(AssignmentParser.parse("#cursive:").warnings.isNotEmpty())
    }
}
