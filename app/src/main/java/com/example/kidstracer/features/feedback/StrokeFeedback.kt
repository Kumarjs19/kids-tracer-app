package com.example.kidstracer.features.feedback

import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokePath
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Records the child's finger paths (in stroke units) while tracing one letter. */
class AttemptRecorder(private val now: () -> Long = { System.currentTimeMillis() }) {
    private val done = mutableListOf<Pair<Int, List<Pt>>>()
    private var cur: MutableList<Pt>? = null
    private var curStroke = 0
    private var startedAt: Long? = null

    /** [stroke] is the stroke of the letter that the child is at. */
    fun begin(stroke: Int = 0) { end(); curStroke = stroke; cur = mutableListOf(); if (startedAt == null) startedAt = now() }
    fun add(x: Float, y: Float) { cur?.add(Pt(x, y)) }
    fun end() { cur?.let { if (it.size >= 2) done += curStroke to it }; cur = null }

    /** Forgets the drag in progress (it became a pinch) without touching earlier strokes. */
    fun cancelCurrent() { cur = null }

    /** Forget the most recent drag, such as a scribble. */
    fun discardLast() { end(); if (done.isNotEmpty()) done.removeAt(done.lastIndex) }

    /** Forget every drag of [stroke] and of the strokes after it (used by Undo). */
    fun dropFrom(stroke: Int) { cur = null; done.removeAll { it.first >= stroke } }

    /** Forget everything (used by Erase). */
    fun clear() { cur = null; done.clear(); startedAt = null }

    fun drags(): List<List<Pt>> { end(); return done.map { it.second } }
    fun elapsedMs(): Long = startedAt?.let { now() - it } ?: 0L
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
    /** Share of strokes that began near the red start dot, 0..100. */
    val startPct: Int = 100,
    /** Share of strokes drawn in the right order, 0..100. */
    val orderPct: Int = 100,
)

/**
 * How much each part of a tracing counts. These are starting values for the pilot, not validated
 * educational thresholds: keep them here, in one place, so an educator's samples can tune them.
 * They are normalised, so only the proportions matter.
 */
data class ScoreWeights(
    val path: Float = 0.35f,
    val direction: Float = 0.20f,
    val start: Float = 0.15f,
    val order: Float = 0.15f,
    val completion: Float = 0.15f,
) {
    val total: Float get() = path + direction + start + order + completion
    companion object { val DEFAULT = ScoreWeights() }
}

/**
 * Rule-based handwriting feedback. No AI and no network: it compares the child's finger path
 * with the guide strokes (how close, how complete, how many lifts, which direction, how smooth).
 */
object StrokeAnalyzer {
    private const val ON_LINE = 10f
    private const val NEAR = 20f
    private const val SPACING = 3f
    private const val START_TOL = 15f

    fun analyze(glyph: Glyph, attempt: TraceAttempt, weights: ScoreWeights = ScoreWeights.DEFAULT): CharFeedback {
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

        // Which guide stroke each drag was aiming at.
        val aim = attempt.drags.map { bestGuide(it, guides) }

        var wrongDir = 0
        attempt.drags.forEachIndexed { i, d ->
            val g = guides[aim[i]]
            if (g.size >= 5 && length(g) > 15f &&
                dist(d.first(), g.last()) + 1f < dist(d.first(), g.first()) &&
                dist(d.last(), g.first()) + 1f < dist(d.last(), g.last())
            ) wrongDir++
        }
        val direction = if (drags == 0) 0f else 1f - (wrongDir.toFloat() / drags).coerceAtMost(1f)

        // A child who lifts the finger half way and goes on is still drawing the same stroke.
        val begins = aim.indices.filter { i -> i == 0 || aim[i] != aim[i - 1] }

        // Start point: did each stroke begin near its red dot?
        val startOk = begins.count { i -> dist(attempt.drags[i].first(), guides[aim[i]].first()) <= START_TOL }
        val start = if (drags == 0) 0f else startOk.toFloat() / begins.size

        // Order: the n-th stroke should be aimed at the n-th guide stroke.
        val orderOk = begins.indices.count { n -> aim[begins[n]] == n }
        val order = (orderOk.toFloat() / maxOf(expected, begins.size)).coerceIn(0f, 1f)

        // Path similarity looks both ways: the finger stayed near the letter, and the letter was covered.
        val path = 0.5f * accuracy + 0.5f * coverage

        val wobble = attempt.drags.sumOf { length(it).toDouble() }.toFloat() / guides.sumOf { length(it).toDouble() }.toFloat()

        val w = weights
        val weighted = (w.path * path + w.direction * direction + w.start * start + w.order * order + w.completion * coverage) / w.total
        // A letter that was only partly traced cannot score well however tidy that part was.
        val raw = (coverage / 0.9f).coerceAtMost(1f) * 100f * weighted
        val score = raw.roundToInt().coerceIn(0, 100)
        // Stars never outrun how much of the letter was actually traced.
        val byScore = when { score >= 80 -> 3; score >= 55 -> 2; else -> 1 }
        // A stroke drawn the wrong way is a habit worth changing, so it never earns all three.
        val stars = minOf(byScore, if (coverage >= 0.85f) 3 else if (coverage >= 0.6f) 2 else 1, if (wrongDir > 0) 2 else 3)

        val tips = buildList {
            if (wrongDir > 0) add("Start each stroke at the red dot and follow the arrow's direction.")
            if (expected > 1 && order < 1f && extra == 0 && missing == 0) add("Do the strokes in the same order as the grey letter.")
            if (onLine < 0.65f) add("Try to stay closer to the grey letter.")
            else if (wrongDir == 0 && start < 0.7f) add("Start each stroke at the red dot.")
            if (coverage < 0.9f) add("Trace all the way to the end of each stroke.")
            if (extra > 0) add("Next time, try each stroke in one go without lifting your finger.")
            if (missing > 0) add("Lift your finger between strokes, like in the grey letter.")
            if (wobble > 1.8f) add("Go a little slower for a smoother line.")
            if (isEmpty()) add("Lovely tracing!")
        }.take(3)

        return CharFeedback(attempt.ch, true, score, stars, (onLine * 100).roundToInt(), (coverage * 100).roundToInt(),
            drags, expected, wrongDir, tips, (start * 100).roundToInt(), (order * 100).roundToInt())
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
