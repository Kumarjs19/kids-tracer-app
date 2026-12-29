package com.example.kidstracer.features.worksheet

import com.example.kidstracer.features.feedback.StrokeAnalyzer
import com.example.kidstracer.features.feedback.TraceAttempt
import com.example.kidstracer.features.worksheet.data.*
import com.example.kidstracer.features.worksheet.engine.StrokeProgress
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Random

/** A stroke has to be drawn the way it goes. */
class DirectionTest {
    private fun file(name: String) = listOf("src/main/assets/$name", "app/src/main/assets/$name").map(::File).first { it.exists() }.readText()
    private val print by lazy { StrokeLibrary.parse(file("kidstracer_stroke_data.json")).let { l -> l.chars.map { l.glyph(it)!! } } }
    private val cursive by lazy { StrokeLibrary.parse(file("kidstracer_cursive_stroke_data.json")).let { l -> l.chars.map { l.glyph(it)!! } } }

    private fun line(g: Glyph, i: Int, back: Boolean = false) = StrokePath.resample(g.strokes[i].polyline, 2f).let { if (back) it.reversed() else it }
    private fun long(g: Glyph, i: Int) = line(g, i).zipWithNext { a, b -> kotlin.math.hypot(a.x - b.x, a.y - b.y) }.sum() >= 14f
    private fun draw(p: StrokeProgress, l: List<Pt>, wobble: Float = 0f, rnd: Random = Random(1)) {
        p.beginDrag(); l.forEach { p.drag(it.x + (rnd.nextFloat() - .5f) * 2 * wobble, it.y + (rnd.nextFloat() - .5f) * 2 * wobble) }; p.beginDrag()
    }

    @Test fun aStrokeDrawnBackwardsNeverFinishesALetter() {
        val passed = (print + cursive).flatMap { g -> g.strokes.indices.filter { long(g, it) }.flatMap { r -> listOf(0f, 3f).filter { w ->
            val p = StrokeProgress(g); g.strokes.indices.forEach { draw(p, line(g, it, it == r), w, Random(r + g.ch.code.toLong())) }; p.isComplete
        }.map { "${g.ch}$r wobble $it" } } }
        assertEquals(emptyList<String>(), passed)
    }

    @Test fun theChildIsToldAndTheCarefulLineAfterItCounts() {
        val silent = mutableListOf<String>()
        for (g in print + cursive) for (r in g.strokes.indices.filter { long(g, it) }) {
            val p = StrokeProgress(g)
            for (i in 0 until r) draw(p, line(g, i))
            draw(p, line(g, r, back = true)); assertEquals("${g.ch}$r", r, p.strokeIndex)
            if (!p.wrongWay && !p.scribbled) silent += "${if (g in print) "print" else "cursive"} ${g.ch}$r"
            for (i in r until g.strokes.size) draw(p, line(g, i))
            assertTrue("${g.ch}$r cannot be finished afterwards", p.isComplete); assertFalse(p.wrongWay)
        }
        assertEquals("nothing is said about", emptyList<String>(), silent)
    }

    @Test fun wobblyFastAndBrokenLinesTheRightWayStillPass() {
        val bad = mutableListOf<String>()
        fun assertTrue(what: String, ok: Boolean) { if (!ok) bad += what }
        for (g in print + cursive) for (seed in 1..20) {
            val rnd = Random(seed * 1000L + g.ch.code)
            StrokeProgress(g).also { p -> g.strokes.indices.forEach { draw(p, StrokePath.resample(g.strokes[it].polyline, 4f), 5f, rnd) }; assertTrue("wobbly '${g.ch}' $seed", p.isComplete) }
            StrokeProgress(g).also { p -> g.strokes.forEach { draw(p, StrokePath.resample(it.polyline, 25f), 3f, rnd) }; assertTrue("fast '${g.ch}' $seed", p.isComplete) }
            StrokeProgress(g).also { p -> g.strokes.indices.forEach { i -> line(g, i).chunked(9).forEach { draw(p, it, 3f, rnd) } }; assertTrue("broken '${g.ch}' $seed", p.isComplete) }
        }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun threeStarsAreOnlyForStrokesTheRightWay() {
        for (g in print) for (r in g.strokes.indices.filter { long(g, it) }) {
            val f = StrokeAnalyzer.analyze(g, TraceAttempt(g.ch, g.strokes.indices.map { line(g, it, it == r) }, true, 4000))
            if (f.wrongDirection > 0) assertTrue("${g.ch}$r", f.stars < 3)
        }
    }

    @Test fun theArrowPointsAlongEveryStroke() {
        for (g in print + cursive) for (r in g.strokes.indices.filter { long(g, it) }) {
            val l = line(g, r); val (tip, way) = StrokePath.ahead(g.strokes[r].polyline, l.first(), 17f)!!
            // A line that runs back over itself passes the arrow twice, so any part of it near the start will do.
            assertTrue("${g.ch}$r", (3..10).filter { it < l.size }.any { i ->
                val a = l[maxOf(0, i - 2)]; val b = l[minOf(l.lastIndex, i + 1)]
                kotlin.math.hypot(l[i].x - tip.x, l[i].y - tip.y) < 2f && (b.x - a.x) * way.x + (b.y - a.y) * way.y > 0
            })
        }
    }
}
