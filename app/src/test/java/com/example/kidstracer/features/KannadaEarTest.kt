package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

class KannadaEarTest {
    /** The numbers come from the Python code that belongs to the model, for the same sound. */
    @Test fun theSoundPictureIsTheOneTheModelLearnedFrom() {
        val x = FloatArray(4000) { i -> (0.3 * sin(2 * PI * (200 + i * 0.2) * i / 16000) + 0.1 * sin(2 * PI * 1500 * i / 16000)).toFloat() }
        val f = SoundPicture.of(x)
        assertEquals(80, f.size); assertEquals(26, f[0].size)
        for ((b, t, v) in listOf(Triple(0, 0, 3.633f), Triple(5, 3, 1.146f), Triple(20, 12, .658f), Triple(40, 7, -.546f), Triple(79, 24, 2.163f), Triple(60, 20, -.339f), Triple(10, 25, 0f)))
            assertEquals("band $b, step $t", v, f[b][t], .01f)
        assertTrue(SoundPicture.of(FloatArray(100)).all { r -> r.all { it == 0f } })
    }

    private val ear = KannadaEar(listOf("<blank>", "<unk>", "▁", "ಮ", "ನ", "ೆ", "ನೆ", "▁ಮ", "ರ"))
    /** Each step is nearly sure of one piece. */
    private fun heard(vararg at: Int) = Array(at.size) { t -> KannadaEar.chances(FloatArray(9) { if (it == at[t]) 6f else 0f }) }

    @Test fun aWordFitsInEveryWayItCanBeCut() {
        assertEquals(setOf(listOf(7, 6), listOf(7, 4, 5), listOf(2, 3, 6), listOf(2, 3, 4, 5)), ear.cuts("ಮನೆ").toSet())
        for (h in listOf(heard(0, 7, 7, 0, 6, 0), heard(7, 4, 5), heard(2, 3, 0, 6))) {
            assertTrue(ear.says(h, "ಮನೆ")); assertTrue(ear.fit(h, "ಮನೆ") > ear.fit(h, "ಮರ")); assertEquals("ಮನೆ", ear.reading(h))
        }
        assertFalse(ear.says(heard(0, 0, 0, 0), "ಮನೆ")); assertFalse("not in the pieces", ear.says(heard(0, 7), "ಕ")); assertFalse(ear.says(emptyArray(), "ಮನೆ"))
    }

    @Test fun allSpreadsOverTimeAreCounted() {
        // One piece over three steps: every place and length, counted by hand.
        val e = KannadaEar(listOf("<blank>", "<unk>", "▁ಮ")); val p = listOf(.7, .2, .5)
        val h = Array(3) { t -> floatArrayOf(ln(1 - p[t] - .01).toFloat(), ln(.01).toFloat(), ln(p[t]).toFloat()) }
        fun b(t: Int) = 1 - p[t] - .01
        val sum = p[0] * b(1) * b(2) + b(0) * p[1] * b(2) + b(0) * b(1) * p[2] + p[0] * p[1] * b(2) + b(0) * p[1] * p[2] + p[0] * p[1] * p[2]
        val best = h.sumOf { r -> r.maxOrNull()!!.toDouble() }
        assertEquals(sum, exp(e.fit(h, "ಮ") + best), 1e-5)
    }

    @Test fun listeningEndsAfterTheWordAndGivesUpInSilence() {
        fun part(v: Float) = FloatArray(800) { if (it % 2 == 0) v else -v }   // 50 ms
        fun run(l: List<Float>): Pair<Int, Boolean> { val w = WordEnd(); l.forEachIndexed { i, v -> if (w.add(part(v), 800)) return i + 1 to w.spoke }; return -1 to w.spoke }
        assertEquals("a word of half a second, then 0.7 s of quiet", 10 + 10 + 14 to true, run(List(10) { .001f } + List(10) { .2f } + List(40) { .001f }))
        assertEquals(100 to false, run(List(200) { .001f }))
        assertEquals("a click is not a word", false, run(List(10) { .001f } + .3f + List(200) { .001f }).second)
        assertEquals("it never listens for ever", 180 to true, run(List(400) { .3f }))
    }

    @Test fun theReplyNeverSaysTheChildWasWrong() {
        assertEquals("⭐ I heard ಮನೆ!", SayKannada.reply(KannadaHeard.Yes("ಮನೆ"), "ಮನೆ", 1))
        assertTrue("“ಮರ”" in SayKannada.reply(KannadaHeard.NotYet("ಮರ"), "ಮನೆ", 1))
        assertTrue("grown-up" in SayKannada.reply(KannadaHeard.NotYet(""), "ಮನೆ", 2))
        assertTrue(SayKannada.canHear("ಮನೆ")); assertFalse(SayKannada.canHear("ಮ"))
    }
}
