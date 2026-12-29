package com.example.kidstracer.features.worksheet

import com.example.kidstracer.features.feedback.StrokeAnalyzer
import com.example.kidstracer.features.feedback.TraceAttempt
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressSummarizer
import com.example.kidstracer.features.progress.Record
import com.example.kidstracer.features.worksheet.data.*
import com.example.kidstracer.features.worksheet.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Random
import kotlin.math.abs
import kotlin.math.hypot

/** Words in joined cursive: how they are typed, drawn, laid out and traced. */
class JoinedWordTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map(::File).first { it.exists() }.readText()
    private val lib = CompositeGlyphLibrary(
        StrokeLibrary.parse(asset("kidstracer_stroke_data.json")),
        CursiveGlyphs.remap(StrokeLibrary.parse(asset("kidstracer_cursive_stroke_data.json"))),
    )
    private fun text(w: String) = w.map { CursiveGlyphs.charFor(it)!! }.joinToString("")
    private fun word(w: String) = lib.shapes(text(w)).single()
    private val words = "cat sun dog egg quiz jump fox web very boat love bird zoo apple with Kumar India orange".split(" ")
    private val pairs = ('a'..'z').flatMap { a -> ('a'..'z').map { b -> "$a$b" } }

    @Test fun everyPairOfSmallLettersIsOneLineWithoutJumpsOrStepsBack() {
        for (w in pairs) {
            val g = word(w)
            val line = g.strokes.first().polyline
            line.zipWithNext { a, b -> assertTrue("$w jumps from $a to $b", abs(a.x - b.x) < 15f) }
            assertEquals(w, 1, g.strokes.first().segments.count { it is Segment.MoveTo })
            // The second letter ends well to the right of the first, and nothing leaves the four lines.
            val first = word(w.take(1) + w.take(1)).let { lib.glyph(CursiveGlyphs.charFor(w[0])!!)!! }
            assertTrue(w, g.maxX - g.minX > (first.maxX - first.minX) + 20f)
            assertTrue(w, g.strokes.flatMap { it.polyline }.all { it.y in -2f..102f })
        }
    }

    @Test fun dotsAndCrossesComeAfterTheWholeWord() {
        assertEquals(listOf(1, 2, 3), word("with").strokes.map { it.order })
        val (line, dot, cross) = word("with").strokes
        assertTrue(line.polyline.size > 60)
        assertTrue(dot.start.x < cross.start.x && dot.start.y < 33f)
        // A capital stands in front on its own strokes, then the small letters are one line.
        val k = lib.glyph(CursiveGlyphs.charFor('K')!!)!!.strokes.size
        assertEquals(k + 1, word("Kumar").strokes.size)
        assertTrue(word("Kumar").strokes[k].start.x > word("Kumar").strokes[0].start.x)
    }

    @Test fun wordsAreTypedWithPlusSignsAndOddOnesAreReported() {
        val r = AssignmentParser.parse("#cursive-words:cat+Sun+a1+abcdefghijklm+at A")
        assertEquals(listOf("cat", "Sun", "at", "A"), r.items.map(CursiveGlyphs::readable))
        assertEquals(2, r.warnings.size)
        assertTrue(CursiveGlyphs.isWord(r.items[0])); assertFalse(CursiveGlyphs.isWord("cat")); assertFalse(CursiveGlyphs.isWord(text("a")))
        assertEquals("CAT", CursiveGlyphs.readable(AssignmentParser.parse("#cursive-words:cat", CaseMode.UPPER).items[0]))
    }

    @Test fun aSheetKeepsJoinedWordsOnTheLineAndNamesThem() {
        val plan = SheetPlanner(lib).plan(AssignmentSpec(input = "#cursive-words:cat+orange"))
        assertEquals(listOf("cat", "orange"), plan.pages.flatMap { it.rows }.mapNotNull { it.caption })
        for (row in plan.pages.flatMap { it.rows }) for (c in row.cells)
            assertTrue(c.x + word(CursiveGlyphs.readable(c.text)).advance * row.scale <= plan.pageWidth - plan.margin + 1f)
        // Print words are still set letter by letter.
        assertEquals(3, lib.shapes("cat").size)
    }

    private fun follow(p: StrokeProgress, line: List<Pt>, step: Float, wobble: Float, liftEvery: Int = 0) {
        val rnd = Random(7)
        p.beginDrag()
        StrokePath.resample(line, step).forEachIndexed { i, it ->
            if (liftEvery > 0 && i % liftEvery == liftEvery - 1) p.beginDrag()
            p.drag(it.x + (rnd.nextFloat() - .5f) * 2 * wobble, it.y + (rnd.nextFloat() - .5f) * 2 * wobble)
        }
        p.beginDrag()
    }

    @Test fun aWordCanBeTracedAlsoWithAWobbleAndLiftedFingers() {
        for (w in words + pairs) for ((step, wobble, lift) in listOf(Triple(3f, 0f, 0), Triple(8f, 4f, 0), Triple(8f, 3f, 9))) {
            val g = word(w); val p = StrokeProgress(g)
            g.strokes.forEach { follow(p, it.polyline, step, wobble, lift) }
            assertTrue("$w step $step wobble $wobble lift $lift: ${p.strokeIndex} of ${p.strokeCount}", p.isComplete)
        }
    }

    @Test fun aLiftedFingerSeesHowFarItCame() {
        val g = word("cat"); val p = StrokeProgress(g)
        assertTrue(p.followed.isEmpty())
        val line = g.strokes[0].polyline
        follow(p, line.take(line.size / 2), 3f, 0f)
        val at = line[line.size / 2 - 1]
        assertTrue(hypot(p.followed.last().x - at.x, p.followed.last().y - at.y) < 25f)
        assertEquals(0, p.strokeIndex)
    }

    @Test fun aSwipeAcrossTheWordIsNotWriting() {
        val passed = words.filter { w ->
            val g = word(w)
            (36..64 step 4).any { y ->
                val p = StrokeProgress(g)
                follow(p, listOf(Pt(g.minX - 5, y.toFloat()), Pt(g.maxX + 5, y.toFloat())), 3f, 0f)
                p.strokeIndex > 0
            }
        }
        assertEquals(emptyList<String>(), passed)
    }

    @Test fun aScribbleOverTheWordIsNotWriting() {
        val passed = words.filter { w ->
            val g = word(w)
            listOf(4f, 7f, 10f).any { gap ->
                val p = StrokeProgress(g)
                var x = g.minX - 5; var down = true
                val zigzag = ArrayList<Pt>()
                while (x < g.maxX + 5) { zigzag += Pt(x, if (down) 0f else 100f); x += gap; down = !down }
                follow(p, zigzag, 3f, 0f)
                p.strokeIndex > 0
            }
        }
        assertEquals(emptyList<String>(), passed)
    }

    @Test fun aTidyWordScoresHighAndTheReportShowsItInOrdinaryLetters() {
        val g = word("cat")
        val fb = StrokeAnalyzer.analyze(g, TraceAttempt(g.ch, g.strokes.map { StrokePath.resample(it.polyline, 4f) }, true, 5000))
        assertTrue("${fb.score}", fb.score >= 90)
        val s = ProgressSummarizer.summarize(listOf(Record(0L, "child", Activity.TRACE, text("cat"), 1, 1)), 0L)
        assertEquals(listOf("cat (cursive)" to 1), s.traced)
    }

    @Test fun aWordWrittenBackwardsIsNotTakenAndTheChildIsTold() {
        for (w in listOf("hen", "dog", "cat", "sun")) {
            val g = word(w); val p = StrokeProgress(g)
            p.beginDrag(); StrokePath.resample(g.strokes[0].polyline, 2f).reversed().forEach { p.drag(it.x, it.y) }; p.beginDrag()
            assertEquals(w, 0, p.strokeIndex); assertTrue(w, p.wrongWay)
        }
    }
}
