package com.example.kidstracer.features.feedback

import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokePath
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Records the child's finger paths (in stroke units) while tracing one letter. */
class AttemptRecorder(private val now: () -> Long = { System.currentTimeMillis() }) {
    private val done = mutableListOf<List<Pt>>()
    private var cur: MutableList<Pt>? = null
    private var startedAt = 0L

    fun begin() { end(); cur = mutableListOf(); if (startedAt == 0L) startedAt = now() }
    fun add(x: Float, y: Float) { cur?.add(Pt(x, y)) }
    fun end() { cur?.let { if (it.size >= 2) done += it }; cur = null }

    /** Forget the most recent drag (used by Undo). */
    fun discardLast() { end(); if (done.isNotEmpty()) done.removeAt(done.lastIndex) }

    /** Forget everything (used by Erase). */
    fun clear() { cur = null; done.clear(); startedAt = 0L }

    fun drags(): List<List<Pt>> { end(); return done.toList() }
    fun elapsedMs(): Long = if (startedAt == 0L) 0L else now() - startedAt
}

data class TraceAttempt(val ch: Char, val drags: List<List<Pt>>, val completed: Boolean, val durationMs: Long)

/** What the rules found for one letter. Percentages are 0..100. */
data class CharFeedback(
    val ch: Char,
    val completed: Boolean,
    val score: Int,
    val stars: Int,
    val onLinePct: Int,
    val coveragePct: Int,
    val drags: Int,
    val expectedStrokes: Int,
    val wrongDirection: Int,
    val tips: List<String>,
)

/**
 * Rule-based handwriting feedback. No AI and no network: it compares the child's finger path
 * with the guide strokes (how close, how complete, how many lifts, which direction, how smooth).
 */
object StrokeAnalyzer {
    private const val ON_LINE = 10f
    private const val NEAR = 20f
    private const val SPACING = 3f

    fun analyze(glyph: Glyph, attempt: TraceAttempt): CharFeedback {
        val guides = glyph.strokes.map { StrokePath.resample(it.polyline, SPACING) }
        val expected = guides.size
        val pts = attempt.drags.flatten()
        if (!attempt.completed || pts.isEmpty()) {
            return CharFeedback(attempt.ch, false, 0, 0, 0, 0, attempt.drags.size, expected, 0,
                listOf("This letter was skipped. Try it again with the red dot as the start."))
        }
        val allGuide = guides.flatten()

        val onLine = pts.count { nearest(it, allGuide) <= ON_LINE }.toFloat() / pts.size
        val near = pts.count { nearest(it, allGuide) <= NEAR }.toFloat() / pts.size
        val accuracy = 0.6f * onLine + 0.4f * near
        val coverage = allGuide.count { nearest(it, pts) <= ON_LINE }.toFloat() / allGuide.size

        val drags = attempt.drags.size
        val extra = (drags - expected).coerceAtLeast(0)
        val missing = (expected - drags).coerceAtLeast(0)
        val strokeMatch = 1f - ((extra + missing).toFloat() / expected).coerceAtMost(1f)

        var wrongDir = 0
        attempt.drags.forEach { d ->
            val gi = bestGuide(d, guides)
            val g = guides[gi]
            if (g.size >= 5 && length(g) > 15f &&
                dist(d.first(), g.last()) + 1f < dist(d.first(), g.first()) &&
                dist(d.last(), g.first()) + 1f < dist(d.last(), g.last())
            ) wrongDir++
        }

        val wobble = attempt.drags.sumOf { length(it).toDouble() }.toFloat() / guides.sumOf { length(it).toDouble() }.toFloat()
        val steady = 1f - ((wobble - 1.3f) / 1.0f).coerceIn(0f, 1f)

        val raw = (coverage / 0.9f).coerceAtMost(1f) * 100f * (0.35f * accuracy + 0.35f * coverage + 0.15f * strokeMatch + 0.15f * steady) - 5f * wrongDir.coerceAtMost(3)
        val score = raw.roundToInt().coerceIn(0, 100)
        // Stars never outrun how much of the letter was actually traced.
        val byScore = when { score >= 80 -> 3; score >= 55 -> 2; else -> 1 }
        val stars = minOf(byScore, if (coverage >= 0.85f) 3 else if (coverage >= 0.6f) 2 else 1)

        val tips = buildList {
            if (wrongDir > 0) add("Start each stroke at the red dot and follow the arrow's direction.")
            if (onLine < 0.65f) add("Try to stay closer to the grey letter.")
            if (coverage < 0.9f) add("Trace all the way to the end of each stroke.")
            if (extra > 0) add("Draw each stroke in one go without lifting your finger.")
            if (missing > 0) add("Lift your finger between strokes, like in the grey letter.")
            if (wobble > 1.8f) add("Go a little slower for a smoother line.")
            if (isEmpty()) add("Lovely tracing!")
        }.take(3)

        return CharFeedback(attempt.ch, true, score, stars, (onLine * 100).roundToInt(), (coverage * 100).roundToInt(),
            drags, expected, wrongDir, tips)
    }

    /** Average over a word's letters; the tips of the weakest letters come first. */
    fun combine(list: List<CharFeedback>): Pair<Int, List<String>> {
        if (list.isEmpty()) return 0 to emptyList()
        val avg = list.map { it.score }.average().roundToInt()
        val tips = list.sortedBy { it.score }.flatMap { it.tips }.filter { it != "Lovely tracing!" }.distinct().take(3)
        return avg to tips.ifEmpty { listOf("Lovely tracing!") }
    }

    fun starsFor(score: Int) = when { score >= 80 -> 3; score >= 55 -> 2; score > 0 -> 1; else -> 0 }

    private fun dist(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)
    private fun nearest(p: Pt, set: List<Pt>): Float = set.minOf { dist(p, it) }
    private fun length(l: List<Pt>): Float { var s = 0f; for (i in 1 until l.size) s += dist(l[i - 1], l[i]); return s }
    private fun bestGuide(drag: List<Pt>, guides: List<List<Pt>>): Int {
        var best = 0; var bestD = Float.MAX_VALUE
        guides.forEachIndexed { i, g ->
            val d = drag.sumOf { nearest(it, g).toDouble() }.toFloat() / drag.size
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }
}
