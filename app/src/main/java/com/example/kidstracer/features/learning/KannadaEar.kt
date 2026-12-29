package com.example.kidstracer.features.learning

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Turns a recording into the picture of sound that the speech model reads: how strong 80 bands of pitch are, a hundred times a second. */
object SoundPicture {
    const val RATE = 16000
    const val BANDS = 80
    private const val FFT = 512
    private const val STEP = 160
    private const val WINDOW = 400

    private val window = FloatArray(FFT).also { w -> for (i in 0 until WINDOW) w[(FFT - WINDOW) / 2 + i] = (0.5 * (1 - cos(2 * PI * i / (WINDOW - 1)))).toFloat() }
    private val bands: Array<FloatArray> = run {
        val step = ln(6.4) / 27
        fun mel(f: Double) = if (f < 1000) f * 3 / 200 else 15 + ln(f / 1000) / step
        fun hz(m: Double) = if (m < 15) m * 200 / 3 else 1000 * exp(step * (m - 15))
        val at = DoubleArray(BANDS + 2) { hz(mel(RATE / 2.0) * it / (BANDS + 1)) }
        Array(BANDS) { b ->
            FloatArray(FFT / 2 + 1) { j ->
                val f = j * RATE.toDouble() / FFT
                val h = if (f <= at[b + 1]) (f - at[b]) / (at[b + 1] - at[b]) else (at[b + 2] - f) / (at[b + 2] - at[b + 1])
                (max(0.0, h) * 2 / (at[b + 2] - at[b])).toFloat()
            }
        }
    }

    /** One row of time steps for each band. The number of steps that count is the length of [sound] / 160; one more stays 0. */
    fun of(sound: FloatArray): Array<FloatArray> {
        val steps = sound.size / STEP
        val out = Array(BANDS) { FloatArray(steps + 1) }
        val re = DoubleArray(FFT); val im = DoubleArray(FFT); val power = DoubleArray(FFT / 2 + 1)
        fun at(i: Int) = if (i < 0 || i >= sound.size) 0.0 else sound[i].toDouble() - if (i > 0) 0.97 * sound[i - 1] else 0.0
        for (t in 0 until steps) {
            for (i in 0 until FFT) { re[i] = at(t * STEP - FFT / 2 + i) * window[i]; im[i] = 0.0 }
            fft(re, im)
            for (j in power.indices) power[j] = re[j] * re[j] + im[j] * im[j]
            for (b in 0 until BANDS) { var s = 0.0; val w = bands[b]; for (j in power.indices) if (w[j] != 0f) s += w[j] * power[j]; out[b][t] = ln(s + 5.960464477539063e-8).toFloat() }
        }
        if (steps < 2) return Array(BANDS) { FloatArray(steps + 1) }
        for (row in out) {
            var mean = 0.0; for (t in 0 until steps) mean += row[t]; mean /= steps
            var v = 0.0; for (t in 0 until steps) v += (row[t] - mean) * (row[t] - mean)
            val sd = sqrt(v / (steps - 1)) + 1e-5
            for (t in 0 until steps) row[t] = ((row[t] - mean) / sd).toFloat()
        }
        return out
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size; var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val a = re[i]; re[i] = re[j]; re[j] = a; val b = im[i]; im[i] = im[j]; im[j] = b }
        }
        var len = 2
        while (len <= n) {
            val half = len / 2
            for (k in 0 until half) {
                val c = cos(-2 * PI * k / len); val s = sin(-2 * PI * k / len)
                for (i in k until n step len) {
                    val xr = re[i + half] * c - im[i + half] * s; val xi = re[i + half] * s + im[i + half] * c
                    re[i + half] = re[i] - xr; im[i + half] = im[i] - xi; re[i] += xr; im[i] += xi
                }
            }
            len *= 2
        }
    }
}

/**
 * Listens for one word that is already known. It does not write down what somebody says, it only asks how well the sounds fit the word:
 * that is much easier, so a small model on the phone is enough. [pieces] are the parts of words the model knows; the first one is silence.
 */
class KannadaEar(private val pieces: List<String>) {
    private val number = pieces.withIndex().associate { it.value to it.index }

    /** How well the sounds fit [word], for each letter of it. 0 is as good as anything could fit, and less is worse. [heard] has one row of chances (as logarithms) for each step of time. */
    fun fit(heard: Array<FloatArray>, word: String): Float {
        val ways = cuts(word)
        if (heard.isEmpty() || ways.isEmpty()) return -99f
        val best = heard.sumOf { r -> r.maxOrNull()!!.toDouble() }
        return ((ways.map { path(heard, it) }.fold(Double.NEGATIVE_INFINITY, ::plus) - best) / word.length).toFloat().coerceAtLeast(-99f)
    }

    fun says(heard: Array<FloatArray>, word: String): Boolean = fit(heard, word) > ENOUGH

    /** What it would write down by itself. Only shown, so that a child sees what the phone understood. */
    fun reading(heard: Array<FloatArray>): String {
        val b = StringBuilder(); var last = 0
        for (r in heard) { val i = r.indices.maxByOrNull { r[it] }!!; if (i != last && i > 1) b.append(pieces[i]); last = i }
        return b.toString().replace(SPACE, ' ').trim()
    }

    /** Every way to put the word together from the pieces, up to [MOST]. */
    fun cuts(word: String): List<List<Int>> {
        val t = SPACE + word; val out = ArrayList<List<Int>>()
        fun go(from: Int, sofar: List<Int>) {
            if (out.size >= MOST) return
            if (from == t.length) { out += sofar; return }
            for (to in from + 1..t.length) number[t.substring(from, to)]?.let { go(to, sofar + it) }
        }
        go(0, emptyList())
        return out
    }

    /** The chance of these pieces in this order, over all ways to spread them over time (CTC). */
    private fun path(heard: Array<FloatArray>, ids: List<Int>): Double {
        val z = IntArray(ids.size * 2 + 1) { if (it % 2 == 0) 0 else ids[it / 2] }
        var a = DoubleArray(z.size) { Double.NEGATIVE_INFINITY }
        a[0] = heard[0][0].toDouble(); a[1] = heard[0][z[1]].toDouble()
        for (t in 1 until heard.size) {
            val b = DoubleArray(z.size)
            for (k in z.indices) {
                var s = a[k]
                if (k > 0) s = plus(s, a[k - 1])
                if (k > 1 && z[k] != 0 && z[k] != z[k - 2]) s = plus(s, a[k - 2])
                b[k] = s + heard[t][z[k]]
            }
            a = b
        }
        return plus(a[z.size - 1], a[z.size - 2])
    }

    private fun plus(a: Double, b: Double): Double {
        val m = max(a, b)
        return if (m == Double.NEGATIVE_INFINITY) m else m + ln(1 + exp(minOf(a, b) - m))
    }

    companion object {
        private const val SPACE = '▁'
        private const val MOST = 64
        /** Measured with four computer voices: about nine in ten right words pass, and about three in a hundred wrong ones. Not measured with children. */
        const val ENOUGH = -3f

        /** The rows as logarithms of chances that add up to 1. */
        fun chances(row: FloatArray): FloatArray {
            val m = row.maxOrNull()!!; var s = 0.0
            for (x in row) s += exp((x - m).toDouble())
            val l = (m + ln(s)).toFloat()
            return FloatArray(row.size) { row[it] - l }
        }
    }
}

/** Where a word begins and ends in a recording, so that the child does not have to tap when it is done. */
class WordEnd(private val quietMs: Int = 700, private val longestMs: Int = 4000, private val waitMs: Int = 5000) {
    private var floor = -1.0; private var loud = 0; private var quiet = 0; private var all = 0
    val spoke: Boolean get() = loud >= 120

    /** [part] is the newest piece of sound. True when it is time to stop. */
    fun add(part: FloatArray, n: Int): Boolean {
        if (n <= 0) return false
        val ms = n * 1000 / SoundPicture.RATE; all += ms
        var s = 0.0; for (i in 0 until n) s += part[i] * part[i]
        val v = sqrt(s / n)
        if (v > max(0.012, floor * 3)) { loud += ms; quiet = 0 } else { quiet += ms; if (!spoke) loud = 0; floor = if (floor < 0) v else floor * 0.9 + v * 0.1 }
        return if (spoke) quiet >= quietMs || all >= waitMs + longestMs else all >= waitMs
    }
}

/** What the phone made of one try. */
sealed class KannadaHeard {
    data class Yes(val word: String) : KannadaHeard()
    /** [reading] is what it understood instead, or empty. */
    data class NotYet(val reading: String) : KannadaHeard()
    object Silence : KannadaHeard()
    /** The microphone or the model does not work on this phone. */
    object Broken : KannadaHeard()
}

/** What a child reads after a try. The phone can be wrong about a child's voice, so it never says that the child was. */
object SayKannada {
    /** Shorter ones, like a single letter, give the model too little to hear. */
    fun canHear(word: String) = word.length > 2 && ' ' !in word

    fun reply(h: KannadaHeard, word: String, tries: Int): String = when (h) {
        is KannadaHeard.Yes -> "⭐ I heard $word!"
        is KannadaHeard.NotYet -> (if (h.reading.isBlank()) "I could not make out the word." else "I heard “${h.reading}”.") + if (tries < 2) " Say it once more, slowly." else " Sometimes I do not hear well. Say it to a grown-up too!"
        KannadaHeard.Silence -> "I did not hear anything. Tap, wait for the ear, and then speak."
        KannadaHeard.Broken -> "The microphone does not work here. Say the word to a grown-up."
    }
    const val REFUSED = "The microphone is switched off for this app. A grown-up can allow it in the phone's settings."
}
