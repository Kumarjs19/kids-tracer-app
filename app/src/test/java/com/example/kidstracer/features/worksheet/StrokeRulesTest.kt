package com.example.kidstracer.features.worksheet

import com.example.kidstracer.features.feedback.AttemptRecorder
import com.example.kidstracer.features.feedback.Neatness
import com.example.kidstracer.features.feedback.StrokeAnalyzer
import com.example.kidstracer.features.feedback.TraceAttempt
import com.example.kidstracer.features.worksheet.data.*
import com.example.kidstracer.features.worksheet.engine.StrokeProgress
import com.example.kidstracer.features.worksheet.engine.WritingDemo
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Dots, undo, lifted fingers and the demonstration. */
class StrokeRulesTest {
    private fun file(name: String) = listOf("src/main/assets/$name", "app/src/main/assets/$name").map(::File).first { it.exists() }.readText()
    private val print by lazy { StrokeLibrary.parse(file("kidstracer_stroke_data.json")).let { l -> l.chars.map { l.glyph(it)!! } } }
    private val cursive by lazy { StrokeLibrary.parse(file("kidstracer_cursive_stroke_data.json")).let { l -> l.chars.map { l.glyph(it)!! } } }
    private fun glyph(c: Char) = print.first { it.ch == c }
    private fun line(g: Glyph, i: Int) = StrokePath.resample(g.strokes[i].polyline, 2f)

    /** The tracing page without the glass: the same calls in the same order. */
    private class Page(val g: Glyph) {
        val p = StrokeProgress(g); val r = AttemptRecorder { 0L }
        fun draw(l: List<Pt>) { val at = p.strokeIndex; p.beginDrag(); r.begin(at); l.forEach { r.add(it.x, it.y); p.drag(it.x, it.y) }; p.beginDrag(); r.end() }
        fun tap(x: Float, y: Float): Boolean { val at = p.strokeIndex; return p.tap(x, y).also { if (it) { r.begin(at); r.add(x, y); r.add(x + .5f, y); r.end() } } }
        fun undo() { p.undo(); r.dropFrom(p.strokeIndex) }
        fun mark() = StrokeAnalyzer.analyze(g, TraceAttempt(g.ch, r.drags(), p.isComplete, 1000))
    }

    @Test fun aTapMakesTheDot() {
        val dotted = mutableListOf<Char>()
        for (g in print + cursive) {
            val page = Page(g)
            for (i in g.strokes.indices) if (page.p.atDot) {
                dotted += g.ch; val d = g.strokes[i].start
                assertFalse("${g.ch}: a tap far from the dot", page.tap(d.x, d.y + 30f)); assertEquals(i, page.p.strokeIndex)
                assertTrue("${g.ch}: a tap a little beside it", page.tap(d.x + 5f, d.y + 4f)); assertEquals(i + 1, page.p.strokeIndex)
            } else { val s = line(g, i); assertFalse("${g.ch}$i: a tap is no line", page.tap(s[0].x, s[0].y)); assertEquals(0f, page.p.currentFraction, 0f); page.draw(s) }
            assertTrue("${g.ch}", page.p.isComplete); val m = page.mark(); assertEquals("${g.ch} ${m.tips}", 3, m.stars)
        }
        assertEquals("print and cursive", listOf('i', 'j', 'i', 'j'), dotted)
    }

    @Test fun grownUpsReadWhereALetterStandsAndHowBigItIs() {
        for (g in print + cursive) {
            val own = g.strokes.map { it.polyline }
            assertEquals("${g.ch}", "Place and size: like the grey letter", Neatness.of(g, own))
            assertTrue("${g.ch}", Neatness.of(g, own.map { l -> l.map { Pt(it.x + 8f, it.y) } })!!.endsWith(": stands too far to the right"))
            assertTrue("${g.ch}", Neatness.of(g, own.map { l -> l.map { Pt(it.x, it.y - 8f) } })!!.contains("ends 8% of the line height too high"))
        }
        val e = glyph('E'); val small = e.strokes.indices.map { i -> line(e, i).map { Pt(it.x, it.y * .5f) } }
        assertTrue(Neatness.of(e, small)!!.contains("50% too short")); assertEquals(null, Neatness.of(e, emptyList()))
    }

    @Test fun afterUndoOnlyTheNewLineIsJudged() {
        for (g in print) for (r in g.strokes.indices) {
            val clean = Page(g); g.strokes.indices.forEach { clean.draw(line(g, it)) }
            val page = Page(g); for (i in 0 until r) page.draw(line(g, i))
            // The stroke in three untidy pieces, then taken back.
            val l = line(g, r).map { Pt(it.x + 6f, it.y + 3f) }; val n = maxOf(2, l.size / 3)
            l.chunked(n).forEach { if (page.p.strokeIndex == r) page.draw(it) }
            page.undo(); assertTrue("${g.ch}$r", page.p.strokeIndex <= r); assertTrue(page.r.drags().size <= r)
            for (i in page.p.strokeIndex until g.strokes.size) page.draw(line(g, i))
            assertEquals("${g.ch}$r", clean.mark().score, page.mark().score)
        }
    }

    @Test fun liftingTheFingerHalfWayCostsNoMarks() {
        val low = mutableListOf<String>()
        for (g in print) {
            val page = Page(g)
            for (i in g.strokes.indices) line(g, i).let { l -> if (l.size < 12) page.draw(l) else { page.draw(l.take(l.size / 2)); page.draw(l.drop(l.size / 2)) } }
            assertTrue("${g.ch}", page.p.isComplete); val m = page.mark()
            if (m.score < 95) low += "${g.ch} ${m.score} start ${m.startPct} order ${m.orderPct}"
            assertEquals("${g.ch}", 3, m.stars)
        }
        assertEquals(emptyList<String>(), low)
        // The advice is still given.
        val l = glyph('L').let { g -> Page(g).apply { line(g, 0).chunked(15).forEach { draw(it) }; if (!p.isComplete) draw(line(g, 1)) } }
        assertTrue("${l.mark().tips}", l.mark().tips.any { "without lifting" in it })
    }

    @Test fun strokesInTheWrongOrderStillCost() {
        val g = glyph('H'); val o = listOf(2, 1, 0).map { line(g, it) }
        val m = StrokeAnalyzer.analyze(g, TraceAttempt('H', o, true, 1000)); assertTrue(m.orderPct < 50); assertTrue(m.score < 95)
    }

    @Test fun theDemonstrationWritesEveryStrokeInOrder() {
        for (g in print + cursive) {
            val d = WritingDemo(g); assertTrue("${g.ch} ${d.totalMs}", d.totalMs in 500..12_000)
            assertEquals(g.strokes[0].polyline.first(), d.at(0).pen); assertEquals(1, d.at(0).lines.size)
            val counts = (0..d.totalMs step 40).map { d.at(it).lines.size }; assertEquals("one stroke after the other", counts.sorted(), counts); assertEquals(g.strokes.size, counts.last())
            // What it shows is what the child has to do.
            val p = StrokeProgress(g); var at = 1
            for (t in 0..d.totalMs step 16) d.at(t).let { s -> if (s.lines.size != at) { p.beginDrag(); at = s.lines.size }; if (p.strokeIndex == at - 1) p.drag(s.pen.x, s.pen.y) }
            p.beginDrag(); assertTrue("${g.ch}: following the pen finishes the letter", p.isComplete)
        }
    }
}
