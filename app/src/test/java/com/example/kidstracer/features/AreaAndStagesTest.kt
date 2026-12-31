package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Area, the planets and how a plant grows. */
class AreaAndStagesTest {
    private fun asked(g: ShapeGoal) = (1..200).map { ShapeTasks.ask(g, Random(it)) }

    @Test fun aPatchCountsItsSquaresHalvesAndEdge() {
        val p = Patch.of("##", "//"); assertEquals(3, p.area); assertEquals(2, p.cols); assertEquals(2, p.rows)
        assertEquals(10, Patch.box(3, 2).edge); assertEquals(6, Patch.box(3, 2).area)
        assertEquals("a hole has an edge too", 16, Patch.of("###", "#.#", "###").edge)
    }

    @Test fun everyHalfHasAPartnerAndNoSquareIsThereTwice() {
        for (g in listOf(ShapeGoal.COVER, ShapeGoal.COVER_MORE, ShapeGoal.HALVES, ShapeGoal.EDGE)) for (q in asked(g).flatten()) for (p in q.figure!!.patches) {
            val all = p.cells + p.halves; assertEquals(all.size, all.toSet().size); assertEquals(0, p.halves.size % 2); assertEquals(g == ShapeGoal.HALVES, p.halves.isNotEmpty())
            // The shape hangs together, so that it is one shape and not two.
            val met = mutableSetOf(all[0]); repeat(all.size) { all.filterTo(met) { (x, y) -> met.any { (a, b) -> kotlin.math.abs(a - x) + kotlin.math.abs(b - y) == 1 } } }; assertEquals("$p", all.toSet(), met)
            assertTrue("fits on a small screen", p.cols <= 5 && p.rows <= 4)
        }
    }

    @Test fun aLongerShapeCanCoverLessMoreOrTheSame() {
        for (l in asked(ShapeGoal.COVER_MORE)) {
            val long = l.map { q -> q.figure!!.patches.sortedByDescending { it.cols }.let { (a, b) -> a.area.compareTo(b.area) } }
            assertEquals(setOf(-1, 0, 1), long.toSet())
        }
    }

    @Test fun thePlaceOfTheAnswerTellsNothing() {
        for (g in listOf(ShapeGoal.COVER, ShapeGoal.HALVES, ShapeGoal.EDGE, ShapeGoal.PLANETS, ShapeGoal.GROW)) {
            val at = asked(g).flatten().groupingBy { it.answerIndex }.eachCount(); assertEquals("$g", setOf(0, 1, 2), at.keys)
            assertTrue("$g $at", at.values.all { it > 120 })
            // Nor does its size: the right number is not always the biggest or the one in the middle.
            if (g == ShapeGoal.COVER) assertTrue(asked(g).flatten().map { q -> q.options.map { it.toInt() }.sorted().indexOf(q.options[q.answerIndex].toInt()) }.toSet().size == 3)
        }
    }

    @Test fun stagesAskForTheOneThatIsHidden() {
        assertEquals("Mercury, Venus, Earth, Mars, Jupiter, Saturn, Uranus, Neptune", StageRow.PLANETS.names.joinToString(", "))
        for (g in listOf(ShapeGoal.PLANETS, ShapeGoal.GROW)) for (l in asked(g)) {
            assertEquals(3, l.size); assertEquals("three different places", 3, l.map { it.figure!!.stages!!.hidden }.toSet().size)
            for (q in l) {
                val s = q.figure!!.stages!!; val right = q.options[q.answerIndex]; val before = s.row.names.getOrNull(s.hidden - 1)
                assertEquals(s.row.names[s.hidden], right); assertEquals(3, q.options.toSet().size)
                assertFalse("the screen reader does not tell", right in q.figure!!.spoken); assertFalse(right in q.prompt); assertFalse("nor does the help", right in q.explanation)
                if (before != null && "next after" in q.prompt) assertTrue(q.prompt, before in q.prompt)
                assertEquals(StepKind.STAGES, q.kind)
            }
        }
        for (g in listOf(ShapeGoal.PLANETS, ShapeGoal.GROW)) assertEquals(-1, ShapeTasks.example(g)!!.stages!!.hidden)
        assertNull("other lessons have no such row", ShapeTasks.example(ShapeGoal.COVER)!!.stages)
    }
}
