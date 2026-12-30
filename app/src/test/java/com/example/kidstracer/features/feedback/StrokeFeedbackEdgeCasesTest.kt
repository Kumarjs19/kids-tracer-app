package com.example.kidstracer.features.feedback

import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokeLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StrokeFeedbackEdgeCasesTest {
    private val library: StrokeLibrary by lazy {
        val file = listOf("src/main/assets/kidstracer_stroke_data.json", "app/src/main/assets/kidstracer_stroke_data.json")
            .map(::File).first { it.exists() }
        StrokeLibrary.parse(file.readText())
    }

    private fun glyph(ch: Char): Glyph = library.glyph(ch)!!

    @Test fun cancelingAnInProgressDragKeepsEarlierDrags() {
        val recorder = AttemptRecorder { 1_000L }
        recorder.begin(0)
        recorder.add(0f, 0f)
        recorder.add(1f, 1f)
        recorder.end()

        recorder.begin(1)
        recorder.add(2f, 2f)
        recorder.add(3f, 3f)
        recorder.cancelCurrent()
        recorder.add(4f, 4f)

        assertEquals(1, recorder.drags().size)
        assertEquals(listOf(Pt(0f, 0f), Pt(1f, 1f)), recorder.drags().single())
    }

    @Test fun tracingWithoutCompletionDoesNotReceiveCreditEvenWithInk() {
        val g = glyph('A')
        val attempt = TraceAttempt(g.ch, g.strokes.map { it.polyline }, completed = false, durationMs = 100)

        val feedback = StrokeAnalyzer.analyze(g, attempt)

        assertFalse(feedback.completed)
        assertEquals(0, feedback.score)
        assertEquals(0, feedback.stars)
        assertEquals(g.strokes.size, feedback.drags)
        assertTrue(feedback.tips.isNotEmpty())
    }

    @Test fun aClockStartingAtZeroStillMeasuresElapsedTime() {
        var now = 0L
        val recorder = AttemptRecorder { now }
        recorder.begin()
        now = 25L

        assertEquals(25L, recorder.elapsedMs())
    }
}
