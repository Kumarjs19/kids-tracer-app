package com.example.kidstracer.features.worksheet

import com.example.kidstracer.features.worksheet.data.CompositeGlyphLibrary
import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.data.PatternGlyphs
import com.example.kidstracer.features.worksheet.data.PictureCues
import com.example.kidstracer.features.worksheet.data.StrokeLibrary
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.features.worksheet.engine.AssignmentParser
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.CaseMode
import com.example.kidstracer.features.worksheet.engine.Ruling
import com.example.kidstracer.features.worksheet.engine.SheetPlanner
import com.example.kidstracer.features.worksheet.engine.StrokeProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PatternsTest {
    private val letters: StrokeLibrary by lazy {
        val f = listOf("src/main/assets/kidstracer_stroke_data.json", "app/src/main/assets/kidstracer_stroke_data.json").map(::File).first { it.exists() }
        StrokeLibrary.parse(f.readText())
    }
    private val lib by lazy { CompositeGlyphLibrary(letters) }

    @Test fun twelvePatternsExistAndStayInsideTheWritingArea() {
        assertEquals(12, PatternGlyphs.names.size)
        for (name in PatternGlyphs.names) {
            val g = lib.glyph(PatternGlyphs.charFor(name)!!)!!
            assertEquals(1, g.strokes.size)
            g.strokes[0].polyline.forEach { assertTrue("$name x ${it.x}", it.x in 0f..100f); assertTrue("$name y ${it.y}", it.y in 0f..66.7f) }
            assertTrue("$name wide enough to see", g.maxX - g.minX >= 20f || name == "vertical")
        }
    }

    @Test fun everyPatternCanBeTracedFromStartToEndWithTheGuidedTracer() {
        for (name in PatternGlyphs.names) {
            val g = lib.glyph(PatternGlyphs.charFor(name)!!)!!
            val p = StrokeProgress(g)
            p.beginDrag()
            StrokePath.resample(g.strokes[0].polyline, 2f).forEach { p.drag(it.x, it.y) }
            assertTrue("$name not completed", p.isComplete)
        }
    }

    @Test fun backwardsTracingDoesNotCompleteAPattern() {
        for (name in listOf("horizontal", "circle", "triangle")) {
            val g = lib.glyph(PatternGlyphs.charFor(name)!!)!!
            val p = StrokeProgress(g)
            p.beginDrag()
            StrokePath.resample(g.strokes[0].polyline, 2f).reversed().forEach { p.drag(it.x, it.y) }
            assertFalse("$name accepted backwards", p.isComplete)
        }
    }

    @Test fun parserExpandsPatternsAndGroups() {
        val one = AssignmentParser.parse("#circle")
        assertEquals(1, one.items.size); assertEquals(PatternGlyphs.charFor("circle")!!.toString(), one.items[0])
        assertEquals(5, AssignmentParser.parse("#shapes").items.size)
        assertEquals(4, AssignmentParser.parse("#LINES").items.size)
        assertEquals(3 + 1, AssignmentParser.parse("#curves A").items.size)
        val bad = AssignmentParser.parse("#banana")
        assertTrue(bad.items.isEmpty()); assertTrue(bad.warnings.single().contains("#shapes"))
    }

    @Test fun patternItemsPlanIntoRowsWithALabelCaption() {
        val plan = SheetPlanner(lib).plan(AssignmentSpec(title = "Shapes", input = "#shapes"))
        assertEquals(5, plan.items.size)
        val captions = plan.pages.flatMap { it.rows }.mapNotNull { it.caption }
        assertTrue(captions.contains("Trace: Circle")); assertTrue(captions.contains("Trace: Star"))
        assertTrue(plan.warnings.isEmpty())
    }

    @Test fun labelsAndLetterCuesAreKept() {
        assertEquals("Circle", lib.label(PatternGlyphs.charFor("circle")!!)); assertEquals("A", lib.label('A'))
        assertEquals("Apple", lib.cueFor('a')); assertNull(lib.cueFor(PatternGlyphs.charFor("star")!!))
        assertNotNull(lib.glyph('Z'))
    }

    @Test fun everyLetterHasAPicture() {
        for (c in 'A'..'Z') assertNotNull("picture for $c", PictureCues.emoji(c))
        assertEquals(PictureCues.emoji('A'), PictureCues.emoji('a')); assertNull(PictureCues.emoji('5'))
    }

    @Test fun rulingsDescribeTheirLines() {
        assertTrue(Ruling.FOUR_LINE.descender); assertFalse(Ruling.THREE_LINE.descender)
        assertTrue(Ruling.TWO_LINE.top && Ruling.TWO_LINE.base && !Ruling.TWO_LINE.mid)
        assertTrue(Ruling.SINGLE_LINE.base && !Ruling.SINGLE_LINE.top)
        assertTrue(Ruling.GRID.grid); assertFalse(Ruling.PLAIN.base || Ruling.PLAIN.top || Ruling.PLAIN.grid)
        assertEquals(6, Ruling.values().size)
    }

    private val cursiveMap by lazy {
        val f = listOf("src/main/assets/kidstracer_cursive_stroke_data.json", "app/src/main/assets/kidstracer_cursive_stroke_data.json").map(::File).first { it.exists() }
        CursiveGlyphs.remap(StrokeLibrary.parse(f.readText()))
    }
    private val clib by lazy { CompositeGlyphLibrary(letters, cursiveMap) }

    @Test fun allFiftyTwoCursiveLettersLoadAndKeepTheirOwnIdentity() {
        assertEquals(52, cursiveMap.size)
        val capA = clib.glyph(CursiveGlyphs.charFor('A')!!)!!
        assertEquals("cursive_capital_A", capA.id); assertEquals(2, capA.strokes.size)
        assertEquals("print A is untouched", "A", letters.glyph('A')!!.id.takeLast(1))
        assertEquals('A', clib.plain(capA.ch)); assertEquals("A (cursive)", clib.label(capA.ch))
        assertEquals("Apple", clib.cueFor(capA.ch)); assertEquals("Apple", clib.cueFor(CursiveGlyphs.charFor('a')!!))
    }

    @Test fun everyCursiveLetterCanBeTracedInOrderButNotBackwards() {
        for (letter in ('A'..'Z') + ('a'..'z')) {
            val g = clib.glyph(CursiveGlyphs.charFor(letter)!!)!!
            val p = StrokeProgress(g)
            for (st in g.strokes) { p.beginDrag(); StrokePath.resample(st.polyline, 2f).forEach { p.drag(it.x, it.y) } }
            assertTrue("$letter not completed", p.isComplete)
        }
        for (letter in listOf('A', 'g', 'M', 'B')) {
            val g = clib.glyph(CursiveGlyphs.charFor(letter)!!)!!
            val p = StrokeProgress(g)
            p.beginDrag(); StrokePath.resample(g.strokes[0].polyline, 2f).reversed().forEach { p.drag(it.x, it.y) }
            assertFalse("$letter accepted backwards", p.isComplete)
        }
    }

    @Test fun cursiveTokensExpandAndPlanWithPictureCaptions() {
        assertEquals(26, AssignmentParser.parse("#cursive-caps").items.size)
        assertEquals(26, AssignmentParser.parse("#cursive-small").items.size)
        assertEquals(52, AssignmentParser.parse("#cursive").items.size)
        val plan = SheetPlanner(clib).plan(AssignmentSpec(title = "Cursive", input = "#cursive-small"))
        assertTrue(plan.warnings.isEmpty())
        val caps = plan.pages.flatMap { it.rows }.mapNotNull { it.caption }
        assertTrue(caps.contains("A for Apple")); assertTrue(caps.contains("Z for Zebra"))
    }

    /** The capital and the small letter side by side in cursive, as in print. */
    @Test fun cursivePairsAreTwoLettersAndNotAWord() {
        val r = AssignmentParser.parse("#cursive-caps", CaseMode.PAIR); assertEquals(26, r.items.size); assertTrue(r.warnings.isEmpty())
        assertEquals("Aa", CursiveGlyphs.readable(r.items[0])); assertEquals("Zz", CursiveGlyphs.readable(r.items[25]))
        assertTrue(r.items.all { CursiveGlyphs.isPair(it) && !CursiveGlyphs.isWord(it) })
        assertEquals("both letters are traced and checked one by one", listOf("cursive_capital_A", "cursive_small_a"), clib.shapes(r.items[0]).map { it.id })
        assertEquals("the same from small letters, and never twice", r.items, AssignmentParser.parse("#cursive", CaseMode.PAIR).items)
        assertEquals(listOf("Bb", "Aa"), AssignmentParser.parse("#cursive:bA #cursive:a", CaseMode.PAIR).items.map(CursiveGlyphs::readable))
        assertEquals("other styles stay as they were", 52, AssignmentParser.parse("#cursive").items.size)
        assertTrue("a short word is still joined", CursiveGlyphs.isWord(AssignmentParser.parse("#cursive-words:At").items[0]))
        val plan = SheetPlanner(clib).plan(AssignmentSpec(input = "#cursive-caps", caseMode = CaseMode.PAIR))
        assertEquals(26, plan.items.size); assertTrue(plan.warnings.isEmpty()); assertEquals("A for Apple", plan.pages[0].rows[0].caption)
        assertEquals("cursive caps, each as Aa", plan.spec.readable)
    }
}
