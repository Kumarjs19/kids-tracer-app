package com.example.kidstracer.features.learning

import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.sqrt

/** Tidies a recorded letter sound and turns it into a WAV file. Pure Kotlin, 16-bit mono. */
object SoundClip {
    /** A short hand clap, made here so that the app needs no sound file for it. */
    fun clap(): ShortArray {
        val rnd = kotlin.random.Random(7); val n = RATE / 9
        return ShortArray(n) { i -> (rnd.nextDouble(-1.0, 1.0) * 14000 * kotlin.math.exp(-9.0 * i / n) * minOf(1.0, i / 40.0)).toInt().toShort() }
    }

    const val RATE = 44100
    private const val FRAME = RATE / 100          // 10 ms
    private const val PAD_FRAMES = 2
    private const val MIN_PEAK = 1200
    private const val TARGET_PEAK = 26000

    /** Cuts the silence off both ends and evens out the loudness, so sounds sit close together when blended. Null if nothing was heard. */
    fun tidy(raw: ShortArray): ShortArray? {
        val frames = raw.size / FRAME
        if (frames == 0) return null
        val loud = DoubleArray(frames) { f ->
            var sum = 0.0
            for (i in f * FRAME until (f + 1) * FRAME) sum += raw[i].toDouble() * raw[i]
            sqrt(sum / FRAME)
        }
        val limit = maxOf(150.0, loud.max() * 0.08)
        val first = loud.indexOfFirst { it >= limit }
        val last = loud.indexOfLast { it >= limit }
        if (first < 0) return null
        val cut = raw.copyOfRange((first - PAD_FRAMES).coerceAtLeast(0) * FRAME, (last + 1 + PAD_FRAMES).coerceAtMost(frames) * FRAME)
        val peak = cut.maxOf { abs(it.toInt()) }
        if (peak < MIN_PEAK) return null
        val gain = TARGET_PEAK.toDouble() / peak
        val fade = FRAME / 2
        return ShortArray(cut.size) { i ->
            val edge = minOf(i, cut.size - 1 - i)
            (cut[i] * gain * (if (edge < fade) edge.toDouble() / fade else 1.0)).toInt().toShort()
        }
    }

    fun millis(clip: ShortArray): Int = (clip.size * 1000L / RATE).toInt()

    /** A nudge for the adult recording, or null. It judges only the length; an ear still has to decide. */
    fun advice(kind: PhonemeKind, ms: Int): String? = when {
        kind == PhonemeKind.STOP && ms > 250 -> "This is long for a quick sound. Is it a whole word, or is there an extra \"uh\" at the end?"
        kind == PhonemeKind.HOLD && ms < 300 -> "Try holding this sound a little longer."
        kind != PhonemeKind.HOLD && ms > 700 -> "Try making this sound shorter."
        else -> null
    }

    fun wav(clip: ShortArray): ByteArray {
        val out = ByteArrayOutputStream(44 + clip.size * 2)
        fun le(v: Int, bytes: Int) = repeat(bytes) { out.write(v shr (8 * it) and 0xFF) }
        fun tag(s: String) = out.write(s.toByteArray(Charsets.US_ASCII), 0, s.length)
        val data = clip.size * 2
        tag("RIFF"); le(36 + data, 4); tag("WAVEfmt "); le(16, 4); le(1, 2); le(1, 2)
        le(RATE, 4); le(RATE * 2, 4); le(2, 2); le(16, 2); tag("data"); le(data, 4)
        clip.forEach { le(it.toInt(), 2) }
        return out.toByteArray()
    }
}
