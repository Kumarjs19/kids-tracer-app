package com.example.kidstracer.features

import com.example.kidstracer.features.learning.Plates
import com.example.kidstracer.features.learning.ShapeGoal
import com.example.kidstracer.features.learning.ShapeMoves
import com.example.kidstracer.features.learning.ShapeTasks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

class ShapeMovesTest {
    /** What the pieces make on the screen is what the answer says. */
    @Test fun piecesPushedTogetherFillTheNewShape() {
        val all = (0..40).flatMap { ShapeTasks.ask(ShapeGoal.JOIN, Random(it)) }.distinctBy { it.figure!!.spoken }
        assertEquals(5, all.size)
        for (q in all) {
            val f = q.figure!!; val there = f.shapes.indices.map { ShapeMoves.pushed(f, it, 1f) }
            assertEquals(f.spoken, there.sumOf { ShapeMoves.size(it).toDouble() }, ShapeMoves.size(f.whole).toDouble(), .012)
            for (p in f.whole) assertTrue("${f.spoken}: no piece reaches $p", there.flatten().any { hypot(it.x - p.x, it.y - p.y) < .012f })
            assertEquals(mapOf("a triangle" to 3, "a square" to 4, "a rectangle" to 4, "a shape with 5 sides" to 5)[q.options[q.answerIndex]], f.whole.size)
            for (at in listOf(0f, .5f, 1f)) f.shapes.indices.flatMap { ShapeMoves.pushed(f, it, at) }.forEach { assertTrue("${f.spoken} leaves the picture: $it", it.x in 0f..1f && it.y in 0f..1f) }
        }
    }

    @Test fun dotsAreDealtOutFairly() {
        for (count in 1..6) for (loose in count..count * 9 + count - 1) {
            val where = ShapeMoves.deal(Plates(count, 0, loose)); val on = where.filterNotNull()
            assertEquals(loose, where.size); assertEquals(loose % count, where.count { it == null })
            assertEquals("no two dots on one place", on.size, on.toSet().size); assertEquals(setOf(loose / count), on.groupBy { it.first }.values.map { it.size }.toSet())
        }
    }

    /** A fold that fits lies exactly on the other half. */
    @Test fun aHalfThatIsFoldedFitsOnlyOnAMirrorLine() {
        for ((shape, line, fits) in ShapeTasks.FOLDS) {
            val (a, b) = ShapeMoves.halves(shape, line.first, line.second)
            assertEquals(ShapeMoves.size(shape), ShapeMoves.size(a) + ShapeMoves.size(b), .001f)
            val over = ShapeMoves.folded(b, line.first, line.second, 1f)
            assertEquals("$shape $line", fits, a.size == over.size && over.all { p -> a.any { hypot(it.x - p.x, it.y - p.y) < .01f } })
            assertEquals(b, ShapeMoves.folded(b, line.first, line.second, 0f).zip(b) { p, q -> if (hypot(p.x - q.x, p.y - q.y) < .001f) q else p })
        }
        val s = ShapeTasks.FOLDS[0].first; for ((at, corner) in listOf(.5f to 2, 1f to 0)) assertEquals(0f, ShapeMoves.walk(s, at).let { hypot(it.x - s[corner].x, it.y - s[corner].y) }, .001f)
    }
}
