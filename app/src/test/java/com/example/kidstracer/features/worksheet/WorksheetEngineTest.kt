package com.example.kidstracer.features.worksheet

import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.Segment
import com.example.kidstracer.features.worksheet.data.StrokeLibrary
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.features.worksheet.engine.AssignmentParser
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.AssignmentStore
import com.example.kidstracer.features.worksheet.engine.CaseMode
import com.example.kidstracer.features.worksheet.engine.RowKind
import com.example.kidstracer.features.worksheet.engine.SheetPlanner
import com.example.kidstracer.features.worksheet.engine.StrokeProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WorksheetEngineTest {

    private val library: StrokeLibrary by lazy {
        // Gradle runs unit tests with the module directory (app/) as the working directory.
        val f = listOf("src/main/assets/kidstracer_stroke_data.json", "app/src/main/assets/kidstracer_stroke_data.json")
            .map(::File).first { it.exists() }
        StrokeLibrary.parse(f.readText())
    }

    // ---- path parser -------------------------------------------------------------------

    @Test fun parsesMoveLineCubic() {
        val segs = StrokePath.parse("M 10 0 L 20 66.67 C 1 2, 3 4, 5 6")
        assertEquals(3, segs.size)
        assertTrue(segs[2] is Segment.CubicTo)
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsUnknownCommand() {
        StrokePath.parse("M 0 0 A 1 1 0 0 1 2 2")
    }

    @Test fun flattenEndsAtLastPoint() {
        val poly = StrokePath.flatten(StrokePath.parse("M 0 0 C 0 10, 10 10, 10 0"))
        assertEquals(10f, poly.last().x, 0.001f)
        assertEquals(0f, poly.last().y, 0.001f)
    }

    // ---- real data ---------------------------------------------------------------------

    @Test fun loadsAll62Glyphs() {
        assertEquals(62, library.size)
        for (c in ('A'..'Z') + ('a'..'z') + ('0'..'9')) assertNotNull("missing $c", library.glyph(c))
    }

    @Test fun everyStrokeParsesAndStartMatchesPath() {
        for (c in library.chars) {
            val g = library.glyph(c)!!
            assertTrue("$c has no strokes", g.strokes.isNotEmpty())
            g.strokes.forEach { st ->
                val first = (st.segments.first() as Segment.MoveTo).p
                assertEquals("start x of $c", st.start.x, first.x, 0.06f)
                assertEquals("start y of $c", st.start.y, first.y, 0.06f)
            }
        }
    }

    @Test fun glyphsStayInsideTheViewbox() {
        for (c in library.chars) {
            library.glyph(c)!!.strokes.flatMap { it.polyline }.forEach {
                assertTrue("$c x=${it.x}", it.x in -0.5f..100.5f)
                assertTrue("$c y=${it.y}", it.y in -0.5f..100.5f)
            }
        }
    }

    @Test fun digitFiveHasTwoStrokesAndEightOne() {
        assertEquals(2, library.glyph('5')!!.strokes.size)
        assertEquals(1, library.glyph('8')!!.strokes.size)
    }

    // ---- assignment parser -------------------------------------------------------------

    @Test fun lettersRange() {
        val r = AssignmentParser.parse("A-E")
        assertEquals(listOf("A", "B", "C", "D", "E"), r.items)
    }

    @Test fun numberRangeAndWordsMix() {
        val r = AssignmentParser.parse("cat, DOG 3-5")
        assertEquals(listOf("cat", "DOG", "3", "4", "5"), r.items)
        assertTrue(r.warnings.isEmpty())
    }

    @Test fun caseModes() {
        assertEquals(listOf("CAT"), AssignmentParser.parse("cat", CaseMode.UPPER).items)
        assertEquals(listOf("cat"), AssignmentParser.parse("CAT", CaseMode.LOWER).items)
        assertEquals(listOf("Cat"), AssignmentParser.parse("cAT", CaseMode.TITLE).items)
        assertEquals(listOf("Aa", "Bb", "Cat"), AssignmentParser.parse("A-B cat", CaseMode.PAIR).items)
    }

    @Test fun badInputIsReportedNotSilentlyDropped() {
        val r = AssignmentParser.parse("a-Z 9-3 120-130 hel*lo ಅ ok")
        assertEquals(listOf("ok"), r.items)
        assertEquals(5, r.warnings.size)
        assertTrue(r.warnings.any { it.contains("Kannada") })
    }

    @Test fun sentencesAndSumsAreTyped() {
        val r = AssignmentParser.parse("cat \"The cat sat.\" 2+3=5, 5-1=4 “Is it  hot?” 1-3 stop!")
        assertEquals(listOf("cat", "The cat sat.", "2+3=5", "5−1=4", "Is it hot?", "1", "2", "3", "stop!"), r.items); assertTrue("${r.warnings}", r.warnings.isEmpty())
        assertEquals(1, AssignmentParser.parse("\"This sentence is much too long for one line.\"").warnings.size)
        assertEquals(1, AssignmentParser.parse("\"ಅ\" \"\"").warnings.size)
    }

    @Test fun capsItemCount() {
        val r = AssignmentParser.parse("0-100 a-z A-Z")
        assertEquals(AssignmentParser.MAX_ITEMS, r.items.size)
        assertTrue(r.warnings.any { it.contains("first") })
    }

    // ---- planner -----------------------------------------------------------------------

    @Test fun alphabetFitsOnAFewPagesWithNoOverflow() {
        val plan = SheetPlanner(library).plan(AssignmentSpec(input = "A-Z"))
        assertEquals(26, plan.items.size)
        assertTrue(plan.pages.size in 5..10)
        val bottomLimit = plan.pageHeight - plan.margin - SheetPlanner.FOOTER
        plan.pages.forEach { page ->
            page.rows.forEach { r ->
                assertTrue("row bottom ${r.top + r.height}", r.top + r.height <= bottomLimit + 0.5f)
                r.cells.forEach { c ->
                    assertTrue(c.x >= plan.margin - 0.01f)
                }
            }
        }
    }

    @Test fun rowsNeverOverlap() {
        val plan = SheetPlanner(library).plan(AssignmentSpec(input = "A-Z cat dog"))
        plan.pages.forEach { page ->
            page.rows.zipWithNext().forEach { (a, b) -> assertTrue(b.top >= a.top + a.height) }
        }
    }

    @Test fun eachItemStartsWithOneModelCell() {
        val spec = AssignmentSpec(input = "cat 7", traceRows = 3, blankRows = 2)
        val plan = SheetPlanner(library).plan(spec)
        val rows = plan.pages.flatMap { it.rows }
        assertEquals(2 * (1 + 3 + 2), rows.size)
        val models = rows.filter { it.kind == RowKind.MODEL }
        assertEquals(2, models.size)
        models.forEach { assertEquals(1, it.cells.count { c -> c.model }) }
        assertTrue(rows.filter { it.kind == RowKind.BLANK }.all { it.cells.isEmpty() })
    }

    @Test fun itemRowsAreKeptTogetherOnOnePage() {
        val spec = AssignmentSpec(input = "A-Z", traceRows = 2, blankRows = 1)
        val plan = SheetPlanner(library).plan(spec)
        plan.pages.forEach { page ->
            val models = page.rows.count { it.kind == RowKind.MODEL }
            assertEquals("whole items only", page.rows.size, models * 4)
        }
    }

    @Test fun longWordsShrinkToFitTheLine() {
        val planner = SheetPlanner(library)
        // A narrow page (like a small paper size) forces the sheet scale down.
        val plan = planner.plan(AssignmentSpec(input = "WWWWWWWWWWWW"), pageWidth = 400f, pageHeight = 842f)
        val usable = plan.pageWidth - 2 * plan.margin
        assertTrue(planner.advanceOf("WWWWWWWWWWWW") * plan.scale <= usable + 0.5f)
        assertTrue(plan.scale < SheetPlanner.DEFAULT_SCALE)
        assertTrue(plan.warnings.isEmpty() || plan.scale == SheetPlanner.MIN_SCALE)
    }

    @Test fun letterCaptionUsesWordCue() {
        val plan = SheetPlanner(library).plan(AssignmentSpec(input = "A cat"))
        val model = plan.pages.flatMap { it.rows }.filter { it.kind == RowKind.MODEL }
        assertEquals("A for Apple", model[0].caption)
        assertEquals(null, model[1].caption)
    }

    @Test fun emptyInputGivesOneEmptyPage() {
        val plan = SheetPlanner(library).plan(AssignmentSpec(input = ""))
        assertEquals(1, plan.pages.size)
        assertTrue(plan.pages[0].rows.isEmpty())
    }

    // ---- saved assignments -------------------------------------------------------------

    @Test fun assignmentJsonRoundTrips() {
        val a = AssignmentSpec(title = "Week 3", input = "cat dog", caseMode = CaseMode.TITLE, traceRows = 3, blankRows = 0, showWordCue = false)
        val back = AssignmentStore.decode(AssignmentStore.encode(listOf(a)))
        assertEquals(listOf(a), back)
        assertTrue(AssignmentStore.decode("not json").isEmpty())
    }

    // ---- finger tracing ----------------------------------------------------------------

    private fun trace(p: StrokeProgress, glyph: com.example.kidstracer.features.worksheet.data.Glyph, strokeIdx: Int, reverse: Boolean = false) {
        val pts = StrokePath.resample(glyph.strokes[strokeIdx].polyline, 2f).let { if (reverse) it.reversed() else it }
        pts.forEach { p.touch(it.x, it.y) }
    }

    @Test fun tracingInOrderCompletesTheLetter() {
        val g = library.glyph('A')!!
        val p = StrokeProgress(g)
        for (i in g.strokes.indices) {
            assertFalse(p.isComplete)
            trace(p, g, i)
        }
        assertTrue(p.isComplete)
    }

    @Test fun tracingBackwardsDoesNotComplete() {
        val g = library.glyph('L')!!
        val p = StrokeProgress(g)
        trace(p, g, 0, reverse = true)
        assertFalse("wrong direction must not finish the stroke", p.strokeIndex > 0)
    }

    @Test fun aDragThatTurnsIntoAPinchIsRolledBack() {
        val g = library.glyph('A')!!
        val p = StrokeProgress(g)
        trace(p, g, 0)                       // first stroke finished
        val index = p.strokeIndex
        p.checkpoint()                       // a new drag starts...
        val half = StrokePath.resample(g.strokes[1].polyline, 2f).take(12)
        half.forEach { p.touch(it.x, it.y) } // ...a little progress is made...
        assertTrue(p.currentFraction > 0f)
        p.rollback()                         // ...then a second finger lands
        assertEquals(index, p.strokeIndex)
        assertEquals(0f, p.currentFraction, 0.001f)
    }

    @Test fun scribbleFarAwayDoesNothing() {
        val g = library.glyph('O')!!
        val p = StrokeProgress(g)
        repeat(50) { p.touch(95f, 95f) }
        assertEquals(0, p.strokeIndex)
        assertEquals(0f, p.currentFraction, 0.001f)
    }

    @Test fun everyGlyphCanBeCompletedByTracingItsOwnStrokes() {
        for (c in library.chars) {
            val g = library.glyph(c)!!
            val p = StrokeProgress(g)
            for (i in g.strokes.indices) trace(p, g, i)
            assertTrue("could not complete '$c'", p.isComplete)
        }
    }

    /** A fast swipe: events only every [step] units along the stroke, with a little wobble. */
    private fun swipe(p: StrokeProgress, g: com.example.kidstracer.features.worksheet.data.Glyph, i: Int, step: Float, wobble: Float, viaDrag: Boolean) {
        val rnd = java.util.Random(i.toLong() * 31 + g.ch.code)
        p.beginDrag()
        StrokePath.resample(g.strokes[i].polyline, step).forEach {
            val x = it.x + (rnd.nextFloat() - .5f) * 2 * wobble
            val y = it.y + (rnd.nextFloat() - .5f) * 2 * wobble
            if (viaDrag) p.drag(x, y) else p.touch(x, y)
        }
    }

    @Test fun fastSparseSwipesCompleteEveryGlyph() {
        for (c in library.chars) {
            val g = library.glyph(c)!!
            val p = StrokeProgress(g)
            for (i in g.strokes.indices) swipe(p, g, i, step = 30f, wobble = 4f, viaDrag = true)
            assertTrue("fast swipe could not complete '$c' (stroke ${p.strokeIndex}/${p.strokeCount})", p.isComplete)
        }
    }

    /** Zig-zags across the whole box, over and over, without lifting: covers everything, traces nothing. */
    private fun scribble(p: StrokeProgress, passes: Int = 6, gap: Float = 6f, upright: Boolean = false) {
        p.beginDrag()
        repeat(passes) { pass ->
            var a = 0f; var there = false
            while (a <= 100f) {
                val u = if (pass % 2 == 0) a else 100f - a
                for (v in if (there) listOf(100f, 50f, 0f) else listOf(0f, 50f, 100f)) if (upright) p.drag(u, v) else p.drag(v, u)
                there = !there; a += gap
            }
        }
        p.beginDrag()
    }

    @Test fun scribblingOverTheBoxDoesNotCompleteALetter() {
        val passed = library.chars.filter { c ->
            listOf(3f, 6f, 10f).any { gap -> listOf(true, false).any { up ->
                StrokeProgress(library.glyph(c)!!).also { p -> scribble(p, gap = gap, upright = up) }.isComplete
            } }
        }
        assertEquals("scribbles accepted for", emptyList<Char>(), passed.toList())
    }

    @Test fun aCarefulTracingAfterAScribbleStillCounts() {
        for (c in library.chars) {
            val g = library.glyph(c)!!
            val p = StrokeProgress(g)
            scribble(p)
            for (i in p.strokeIndex until g.strokes.size) swipe(p, g, i, step = 2f, wobble = 0f, viaDrag = true)
            assertTrue("'$c' could not be finished after a scribble", p.isComplete)
        }
    }

    @Test fun wobblyHandsAndLiftedFingersAreStillAccepted() {
        for (c in library.chars) {
            val g = library.glyph(c)!!
            val p = StrokeProgress(g)
            val rnd = java.util.Random(c.code.toLong())
            for (st in g.strokes) StrokePath.resample(st.polyline, 6f).chunked(6).forEach { part ->
                p.beginDrag()
                part.forEach { p.drag(it.x + (rnd.nextFloat() - .5f) * 12, it.y + (rnd.nextFloat() - .5f) * 12) }
                p.beginDrag()
            }
            assertTrue("wobbly '$c' rejected at stroke ${p.strokeIndex}/${p.strokeCount}", p.isComplete)
        }
    }

    @Test fun withoutInterpolationFastSwipesGetStuck() {
        // Single-point touches 30 units apart skip the guide points.
        var stuck = 0
        for (c in library.chars) {
            val g = library.glyph(c)!!
            val p = StrokeProgress(g)
            for (i in g.strokes.indices) swipe(p, g, i, step = 30f, wobble = 4f, viaDrag = false)
            if (!p.isComplete) stuck++
        }
        assertTrue("expected the old behaviour to get stuck on some glyphs", stuck > 0)
    }
}

class QuadraticPathTest {
    @org.junit.Test fun quadraticBecomesTheSameCurveAsACubic() {
        val q = StrokePath.flatten(StrokePath.parse("M 0 0 Q 50 100 100 0"))
        val mid = q[q.size / 2]
        org.junit.Assert.assertEquals(50f, mid.x, 1f); org.junit.Assert.assertEquals(50f, mid.y, 1f)
        org.junit.Assert.assertEquals(Pt(100f, 0f), q.last())
    }
}
