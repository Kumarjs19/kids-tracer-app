package com.example.kidstracer.features.worksheet

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.data.*
import com.example.kidstracer.features.worksheet.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** The seven writing stages, what is kept for each letter, and sentences on lines. */
class WritingPathTest {
    private fun file(name: String) = listOf("src/main/assets/$name", "app/src/main/assets/$name").map(::File).first { it.exists() }.readText()
    private val library by lazy { CompositeGlyphLibrary(StrokeLibrary.parse(file("kidstracer_stroke_data.json"))) }
    private class Store : KeyValueStore {
        val m = mutableMapOf<String, Any>()
        override fun getString(key: String) = m[key] as String?
        override fun putString(key: String, value: String) { m[key] = value }
        override fun getInt(key: String, default: Int) = (m[key] as Int?) ?: default
        override fun putInt(key: String, value: Int) { m[key] = value }
        override fun getLong(key: String, default: Long) = (m[key] as Long?) ?: default
        override fun putLong(key: String, value: Long) { m[key] = value }
        override fun remove(key: String) { m.remove(key) }
    }
    private var day = 100
    private val book = WritingBook(Store(), { day * 86_400_000L + 5 }, { 0L })

    @Test fun everyStageHasStepsThatCanBeWritten() {
        assertEquals(7, WritingStage.values().size); assertEquals(WritingPath.steps.map { it.stage.ordinal }.sorted(), WritingPath.steps.map { it.stage.ordinal })
        assertEquals(WritingPath.steps.size, WritingPath.steps.map { it.id }.distinct().size)
        for (st in WritingStage.values()) assertTrue("$st", WritingPath.of(st).size >= 3)
        for (s in WritingPath.steps) when (s.kind) {
            WritingStep.Kind.TRACE -> { val p = SheetPlanner(library).plan(AssignmentSpec(input = s.input)); assertTrue("${s.id} ${p.warnings}", p.warnings.isEmpty()); assertEquals(s.id, s.input.split(' ').size, p.items.size) }
            WritingStep.Kind.OWN -> assertTrue(s.picture.isNotEmpty())
            else -> assertTrue(s.id, s.input.all { library.glyph(it) != null })
        }
        val letters = WritingPath.of(WritingStage.LETTERS).flatMap { it.input.split(' ') }.map { it.single() }
        assertEquals("every letter and number once", (('a'..'z') + ('A'..'Z') + ('0'..'9') + listOf('+', '−', '=')).sorted(), letters.sorted())
    }

    @Test fun theNextStepNeverGoesBackOverWhatWasSkipped() {
        assertEquals(WritingPath.steps[0], WritingPath.next(emptySet()))
        val w = WritingPath.of(WritingStage.WORDS); assertEquals(w[1], WritingPath.next(setOf(w[0].id)))
        assertEquals("then what was left out", WritingPath.steps[0], WritingPath.next(setOf(WritingPath.steps.last().id)))
        assertNull(WritingPath.next(WritingPath.steps.map { it.id }.toSet()))
    }

    @Test fun aWeakLetterComesBackTheNextDayAndAGoodOneLater() {
        book.add("c", 'a', 60, 0); book.add("c", 'b', 95, 0); book.add("c", 'd', 90, 1); book.add("c", '−', 10, 0)
        assertEquals("not on the same day", emptyList<Char>(), book.due("c"))
        day++; assertEquals("the hardest first", listOf('a', 'd'), book.due("c"))
        book.add("c", 'a', 92, 0); book.add("c", 'a', 20, 0); assertEquals("the first try of a day counts", 92, book.letters("c").getValue('a').last().score)
        day += 2; assertTrue('b' in book.due("c")); assertFalse('a' in book.due("c"))
        book.add("c", 'b', 95, 0); day += 6; assertFalse("after two good days it waits a week", 'b' in book.due("c")); day++; assertTrue('b' in book.due("c"))
        repeat(20) { day++; book.add("c", 'z', 90, 0) }; assertEquals(WritingBook.KEEP, book.letters("c").getValue('z').size)
        assertTrue("another child has its own", book.letters("x").isEmpty())
    }

    @Test fun theFirstWritingStaysNextToTheLatest() {
        fun ink(x: Float) = listOf(SketchStroke(listOf(Pt(x, 1f), Pt(x, 9f)), 1L, 2f))
        assertNull(book.ink("c", "alone:cat")); book.keepInk("c", "alone:cat", ink(1f)); assertNull(book.ink("c", "alone:cat")!!.second)
        book.keepInk("c", "alone:cat", ink(2f)); book.keepInk("c", "alone:cat", ink(3f))
        val (a, b) = book.ink("c", "alone:cat")!!; assertEquals(1f, a[0].points[0].x); assertEquals(3f, b!![0].points[0].x)
        repeat(WritingBook.KEEP_INK) { day++; book.keepInk("c", "s$it", ink(1f)) }; assertNull("the oldest goes", book.ink("c", "alone:cat"))
        book.finish("c", "x"); assertEquals(setOf("x"), book.done("c")); book.forget("c"); assertTrue(book.done("c").isEmpty())
    }

    @Test fun signsAreWrittenLikeLetters() {
        for (c in SignGlyphs.all) {
            val g = library.glyph(c)!!; val p = StrokeProgress(g)
            for (s in g.strokes) { if (p.atDot) assertTrue("$c", p.tap(s.start.x, s.start.y)) else { p.beginDrag(); StrokePath.resample(s.polyline, 2f).forEach { p.drag(it.x, it.y) } }; p.beginDrag() }
            assertTrue("$c", p.isComplete); assertNotNull(SignGlyphs.nameOf(c)); assertNull(library.cueFor(c))
        }
    }

    @Test fun aSentenceFitsEveryPhoneAndIsWrittenWordByWord() {
        val texts = WritingPath.steps.filter { it.kind == WritingStep.Kind.LINES || it.kind == WritingStep.Kind.ALONE }.map { it.input }
        // A small phone, a usual one, one on its side, and a tablet, in dp.
        for ((w, h) in listOf(288f to 260f, 360f to 400f, 640f to 170f, 800f to 900f)) for (t in texts) {
            val s = LineSheet.of(t, library, w, h, 1.5f, .5f)!!
            assertTrue("$t on $w x $h: ${s.unit}", s.high * s.unit <= h + 1 && s.unit >= .6f)
            val all = s.whole.strokes.flatMap { it.polyline }
            assertTrue(t, all.minOf { it.x } >= 0f && all.maxOf { it.x } <= s.wide && all.minOf { it.y } >= 0f && all.maxOf { it.y } <= s.high + 1)
            assertEquals(t, t.filter { it != ' ' }.sumOf { library.glyph(it)!!.strokes.size }, s.whole.strokes.size)
            val p = StrokeProgress(s.whole, 14f)
            s.whole.strokes.forEach { st -> if (p.atDot) p.tap(st.start.x, st.start.y) else { p.beginDrag(); StrokePath.resample(st.polyline, 2f).forEach { p.drag(it.x + 2f, it.y + 2f) } }; p.beginDrag() }
            assertTrue("$t can be finished", p.isComplete)
            val half = StrokeProgress(s.whole, 14f); half.resumeAt(2); assertEquals(minOf(2, s.whole.strokes.size), half.strokeIndex)
        }
        assertNull(LineSheet.of("ಅ", library, 300f, 300f, 1.5f, .5f)); assertNull(LineSheet.of(" ", library, 300f, 300f, 1.5f, .5f))
        // Between two words is more room than between two letters.
        val s = LineSheet.of("no no", library, 800f, 400f, 1f, .5f)!!; val n = library.glyph('n')!!.strokes.size; val o = library.glyph('o')!!.strokes.size
        val xs = s.whole.strokes.map { it.polyline.minOf { p -> p.x } to it.polyline.maxOf { p -> p.x } }
        val inside = xs[n].first - xs.take(n).maxOf { it.second }; val between = xs[n + o].first - xs.take(n + o).maxOf { it.second }
        assertTrue("$inside $between", between > inside + 20)
    }

    @Test fun aSentenceStandsOnTheSheetWithItsSpaces() {
        val plan = SheetPlanner(library).plan(AssignmentSpec(input = "\"I can run.\"")); assertEquals(listOf("I can run."), plan.items); assertTrue("${plan.warnings}", plan.warnings.isEmpty())
        assertTrue(SheetPlanner(library).advanceOf("a a") > SheetPlanner(library).advanceOf("aa") + 20)
    }
}
