package com.example.kidstracer.features

import com.example.kidstracer.features.feedback.ScoreWeights
import com.example.kidstracer.features.feedback.StrokeAnalyzer
import com.example.kidstracer.features.feedback.TraceAttempt
import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokeLibrary
import com.example.kidstracer.features.worksheet.data.StrokePath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TracingScoreTest {
    private val lib: StrokeLibrary by lazy {
        val f = listOf("src/main/assets/kidstracer_stroke_data.json", "app/src/main/assets/kidstracer_stroke_data.json").map(::File).first { it.exists() }
        StrokeLibrary.parse(f.readText())
    }

    private fun drags(g: Glyph, wobble: Float = 0f): List<List<Pt>> =
        g.strokes.map { st -> StrokePath.resample(st.polyline, 2f).mapIndexed { i, p -> Pt(p.x + if (i % 2 == 0) wobble else -wobble, p.y) } }

    private fun attempt(g: Glyph, d: List<List<Pt>>, ms: Long = 4000) = TraceAttempt(g.ch, d, true, ms)

    @Test fun aPerfectTracingScoresFullMarks() {
        for (c in listOf('A', 'E', 'g', '8')) {
            val g = lib.glyph(c)!!
            val fb = StrokeAnalyzer.analyze(g, attempt(g, drags(g)))
            assertEquals("$c", 100, fb.score); assertEquals(3, fb.stars)
            assertEquals(100, fb.startPct); assertEquals(100, fb.orderPct)
        }
    }

    @Test fun theSameStrokesAlwaysGiveTheSameScore() {
        val g = lib.glyph('B')!!
        val a = StrokeAnalyzer.analyze(g, attempt(g, drags(g, 2f)))
        val b = StrokeAnalyzer.analyze(g, attempt(g, drags(g, 2f)))
        assertEquals(a, b)
    }

    @Test fun slowWritingIsNotPenalised() {
        val g = lib.glyph('E')!!
        val fast = StrokeAnalyzer.analyze(g, attempt(g, drags(g), 1500))
        val slow = StrokeAnalyzer.analyze(g, attempt(g, drags(g), 90_000))
        assertEquals(fast.score, slow.score)
    }

    @Test fun aReversedStrokeIsFoundAndExplained() {
        val g = lib.glyph('A')!!
        val d = drags(g).toMutableList(); d[0] = d[0].reversed()
        val fb = StrokeAnalyzer.analyze(g, attempt(g, d))
        assertTrue(fb.wrongDirection >= 1)
        assertTrue(fb.score < 100)
        assertTrue(fb.tips.any { it.contains("direction") })
    }

    @Test fun strokesInTheWrongOrderAreFound() {
        val g = lib.glyph('E')!!
        assertTrue("E needs several strokes", g.strokes.size >= 3)
        val d = drags(g)
        val swapped = listOf(d[1], d[0]) + d.drop(2)
        val fb = StrokeAnalyzer.analyze(g, attempt(g, swapped))
        assertTrue("order ${fb.orderPct}", fb.orderPct < 100)
        assertTrue(fb.score < StrokeAnalyzer.analyze(g, attempt(g, d)).score)
        assertTrue(fb.tips.any { it.contains("order") })
    }

    @Test fun startingAtTheWrongEndIsFound() {
        val g = lib.glyph('l')!!
        val shifted = drags(g).map { s -> s.map { Pt(it.x, it.y) } }.map { it.reversed() }
        val fb = StrokeAnalyzer.analyze(g, attempt(g, shifted))
        assertTrue(fb.startPct < 100 || fb.wrongDirection > 0)
    }

    @Test fun aMissingStrokeCostsMarksButTheRestStillCounts() {
        val g = lib.glyph('E')!!
        val d = drags(g)
        val fb = StrokeAnalyzer.analyze(g, attempt(g, d.dropLast(1)))
        assertTrue(fb.score in 1..99); assertTrue(fb.stars < 3)
    }

    @Test fun weightsAreConfigurableAndOnlyTheirProportionsMatter() {
        val g = lib.glyph('A')!!
        val d = drags(g).toMutableList(); d[0] = d[0].reversed()
        val dflt = StrokeAnalyzer.analyze(g, attempt(g, d)).score
        val dirHeavy = StrokeAnalyzer.analyze(g, attempt(g, d), ScoreWeights(path = 0.05f, direction = 0.8f, start = 0.05f, order = 0.05f, completion = 0.05f)).score
        assertTrue("direction-heavy weights punish a reversed stroke more ($dirHeavy < $dflt)", dirHeavy < dflt)
        val scaled = StrokeAnalyzer.analyze(g, attempt(g, d), ScoreWeights(3.5f, 2.0f, 1.5f, 1.5f, 1.5f)).score
        assertEquals(dflt, scaled)
    }

    @Test fun aSkippedLetterScoresZeroWithAKindTip() {
        val g = lib.glyph('A')!!
        val fb = StrokeAnalyzer.analyze(g, TraceAttempt('A', emptyList(), false, 0))
        assertEquals(0, fb.score); assertEquals(0, fb.stars); assertTrue(fb.tips.isNotEmpty())
    }
}
