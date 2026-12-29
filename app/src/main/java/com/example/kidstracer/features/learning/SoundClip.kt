package com.example.kidstracer.features.learning

import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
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

    /**
     * Only the start of a quick sound: the puff of t before the voice comes in, or the pop of b with a trace of voice. People
     * can hardly say these alone, so "tuh" or even "tiger" is cut down here. [clip] comes from [tidy].
     */
    fun quick(clip: ShortArray, voiced: Boolean): ShortArray {
        val step = RATE / 200                     // 5 ms
        val steps = clip.size / step
        if (steps < 8) return clip
        val loud = DoubleArray(steps) { f -> var s = 0.0; for (i in f * step until (f + 1) * step) s += clip[i].toDouble() * clip[i]; sqrt(s / step) }
        val top = loud.max()
        val from: Int; val to: Int; val fade: Int
        if (voiced) {
            val pop = loud.indexOfFirst { it >= top * 0.6 }
            from = (pop - 16).coerceAtLeast(0) * step; to = (pop + 14) * step; fade = 10 * step
        } else {
            val voice = (0 until steps).firstOrNull { loud[it] >= top * 0.1 && hums(clip, it * step) } ?: steps
            from = 0; to = voice.coerceIn(8, 30) * step; fade = 2 * step
        }
        val cut = clip.copyOfRange(from, to.coerceAtMost(clip.size))
        val gain = TARGET_PEAK.toDouble() / cut.maxOf { abs(it.toInt()) }.coerceAtLeast(1)
        return ShortArray(cut.size) { i -> (cut[i] * gain * minOf(1.0, (cut.size - 1 - i).toDouble() / fade)).toInt().toShort() }
    }

    /**
     * Only the held part of a sound such as m or s, so that the letter's name ("em", "ess") or a word works too. A hum has
     * nearly all its sound low down and a hiss nearly all of it high up, and a vowel has neither. A short piece is evened out
     * and repeated until it lasts [HELD_MS]. [clip] comes from [tidy]; it is returned unchanged when no such part is found.
     */
    fun held(clip: ShortArray, hiss: Boolean): ShortArray {
        val n = RATE / 50; val frames = clip.size / n
        val loud = DoubleArray(frames) { f -> var s = 0.0; for (i in f * n until (f + 1) * n) s += clip[i].toDouble() * clip[i]; sqrt(s / n) }
        val limit = (loud.maxOrNull() ?: return clip) * 0.08
        val parts = ArrayList<IntRange>(); var start = -1
        for (f in 0..frames) {
            val fits = f < frames && loud[f] >= limit && (if (hiss) hisses(clip, f * n, n) else bands(clip, f * n, n).let { it[0] + it[1] } >= 0.8)
            if (fits && start < 0) start = f
            if (!fits && start >= 0) { if (f - start >= 3) parts += start until f; start = -1 }
        }
        // Two such parts are a word: the end of "fish" is not an f, and the middle of "mango" is not an m.
        val only = parts.singleOrNull()?.takeIf { it.count() >= 5 } ?: return clip
        var from = only.first; var to = only.last + 1
        // The first and last frame lean into the sounds next to them.
        if (to - from >= 7) { from++; to-- }
        val level = loud.copyOfRange(from, to).max()
        val piece = DoubleArray((to - from) * n) { i ->
            val at = (i.toDouble() / n - 0.5).coerceIn(0.0, to - from - 1.0); val a = at.toInt(); val b = minOf(a + 1, to - from - 1)
            clip[from * n + i] * level / (loud[from + a] + (loud[from + b] - loud[from + a]) * (at - a))
        }
        val out = repeated(piece, RATE * HELD_MS / 1000, hiss)
        val gain = TARGET_PEAK / out.maxOf { abs(it) }; val fade = RATE / 25
        return ShortArray(out.size) { i -> (out[i] * gain * minOf(1.0, minOf(i, out.size - 1 - i).toDouble() / fade)).toInt().toShort() }
    }

    /** True when the sound is mostly above 3 kHz: then each sample is far from the one before it. */
    private fun hisses(clip: ShortArray, at: Int, n: Int): Boolean {
        var step = 0.0; var all = 1.0
        for (i in at + 1 until at + n) { val d = clip[i].toDouble() - clip[i - 1]; step += d * d; all += clip[i].toDouble() * clip[i] }
        return step / all >= 0.2
    }

    /** [piece] again and again up to [size], each time faded in where it fits the wave best, so that no beat is heard. */
    private fun repeated(piece: DoubleArray, size: Int, hiss: Boolean): DoubleArray {
        if (piece.size >= size) return piece
        val over = RATE * 3 / 100; val out = DoubleArray(size); piece.copyInto(out); var end = piece.size
        while (end < size) {
            val skip = if (hiss) 0 else (0 until minOf(RATE / 75, piece.size - 2 * over) step 4).maxByOrNull { s ->
                var sum = 0.0; for (i in 0 until over step 4) sum += out[end - over + i] * piece[s + i]; sum
            } ?: 0
            for (i in 0 until minOf(piece.size - skip, size - end + over)) {
                val at = end - over + i; val mix = (i.toDouble() / over).coerceAtMost(1.0)
                // Two hisses are strangers, so their power is mixed; two hums are lined up, so their waves are.
                out[at] = if (i >= over) piece[skip + i] else if (hiss) out[at] * sqrt(1 - mix) + piece[skip + i] * sqrt(mix) else out[at] * (1 - mix) + piece[skip + i] * mix
            }
            end = minOf(size, end - over + piece.size - skip)
        }
        return out
    }

    private const val HELD_MS = 700

    /** What a lesson can use of a recording of [p]. */
    fun cut(p: Phoneme, tidied: ShortArray): ShortArray = when {
        p.kind == PhonemeKind.STOP -> quick(tidied, p.voiced)
        p.id in HUMS || p.id in HISSES -> held(tidied, p.id in HISSES)
        else -> tidied
    }

    private val HUMS = setOf("m", "n")
    private val HISSES = setOf("s", "f")

    /** True when 30 ms from [at] repeat themselves 75 to 400 times a second, as a voice does and a puff of air does not. */
    private fun hums(clip: ShortArray, at: Int): Boolean {
        val n = RATE * 3 / 100 / 4
        if (at + 4 * n > clip.size) return false
        val x = DoubleArray(n) { i -> (0 until 4).sumOf { clip[at + 4 * i + it].toDouble() } }
        val rate = RATE / 4
        return (rate / 400..rate / 75).any { lag ->
            var ab = 0.0; var a = 1.0; var b = 1.0
            for (i in 0 until n - lag) { ab += x[i] * x[i + lag]; a += x[i] * x[i]; b += x[i + lag] * x[i + lag] }
            n - lag > lag / 2 && ab / sqrt(a * b) > 0.75
        }
    }

    fun millis(clip: ShortArray): Int = (clip.size * 1000L / RATE).toInt()

    /**
     * What seems wrong with a recording, or null. Adults who are asked for a letter sound often say the whole word, so this
     * looks for that: a quick sound that goes on too long, or a held sound that turns into other sounds. It can miss a short
     * word such as "egg", and it can be wrong, so an ear still decides.
     */
    fun concern(p: Phoneme, clip: ShortArray): String? {
        val (ms, change) = shape(clip)
        val whole = "This sounds like the whole word \"${p.word}\"."
        return when (p.kind) {
            PhonemeKind.STOP -> if (ms > 180) "$whole Say one quick sound and stop."
                else if (!p.voiced && millis(clip) < 60) "There is hardly any puff of air. Whisper it, so that no voice comes after it." else null
            PhonemeKind.GLIDE -> if (ms > 260) "$whole Say only the short sound." else null
            PhonemeKind.VOWEL -> if (closed(p, clip)) "This sounds like the name of the letter. Say only the first sound of \"${p.word}\", with your mouth more open."
                else if (change > 0.08) "$whole Keep your mouth still, so the sound does not change." else null
            PhonemeKind.HOLD -> if (change > 0.12) "$whole Hold one sound, the same from start to end." else if (ms < 600) "Too short. Hold the sound for about a second." else null
        }
    }

    /**
     * True when a, e, o or u was said with the mouth too closed, as in the letter names "ee", "oh" and "you": those have
     * nearly all their sound below 450 Hz. The short i is that low itself, so it cannot be told from "ee" this way.
     */
    private fun closed(p: Phoneme, clip: ShortArray): Boolean {
        if (p.id == "i") return false
        val n = RATE / 50
        val loud = (0 until clip.size / n).map { f -> var s = 0.0; for (i in f * n until (f + 1) * n) s += clip[i].toDouble() * clip[i]; sqrt(s / n) }
        val top = loud.maxOrNull() ?: return false
        var low = 0.0; var open = 1e-9
        for (f in loud.indices) if (loud[f] > top / 2) {
            for (hz in 100..425 step 25) low += tone(clip, f * n, n, hz.toDouble())
            for (hz in 500..1175 step 25) open += tone(clip, f * n, n, hz.toDouble())
        }
        return 10 * log10(open / low.coerceAtLeast(1e-9)) < if (p.id == "e") -15 else -6
    }

    /**
     * How long there is something to hear, and how much the sound changes on the way: 0 is one steady sound, and words are mostly
     * above 0.1. It compares the balance of low and high tones in ten bands, 60 ms at a time.
     */
    internal fun shape(clip: ShortArray): Pair<Int, Double> {
        val n = RATE / 50
        val loud = (0 until clip.size / n).map { f -> var s = 0.0; for (i in f * n until (f + 1) * n) s += clip[i].toDouble() * clip[i]; sqrt(s / n) }
        val top = loud.maxOrNull() ?: 0.0
        if (top == 0.0) return 0 to 0.0
        val heard = loud.indices.filter { loud[it] >= top * 0.12 }
        val frames = heard.map { f -> bands(clip, f * n, n) }
        val lines = frames.chunked(if (frames.size >= 6) 3 else 1).filter { it.size == 3 || frames.size < 6 }.map { part ->
            val v = DoubleArray(BANDS) { b -> ln(part.sumOf { it[b] } / part.size + 0.003) }
            val mean = v.average(); for (b in v.indices) v[b] -= mean
            val size = sqrt(v.sumOf { it * it }).coerceAtLeast(1e-9)
            DoubleArray(BANDS) { v[it] / size }
        }
        val middle = DoubleArray(BANDS) { b -> lines.sumOf { it[b] } / lines.size }
        return heard.size * 20 to 1 - middle.sumOf { it * it }
    }

    /** The share of the sound in each band from 150 Hz to 14 kHz, because much of an s is above 8 kHz, for [n] samples from [at]. */
    private fun bands(clip: ShortArray, at: Int, n: Int): DoubleArray {
        val out = DoubleArray(BANDS) { b ->
            val low = LOW_HZ * (HIGH_HZ / LOW_HZ).pow(b.toDouble() / BANDS); val high = LOW_HZ * (HIGH_HZ / LOW_HZ).pow((b + 1.0) / BANDS)
            (0 until 6).sumOf { k -> tone(clip, at, n, low + (high - low) * k / 6) }
        }
        val all = out.sum().coerceAtLeast(1e-9)
        return DoubleArray(BANDS) { out[it] / all }
    }

    /** How strong one tone is in [n] samples from [at] (Goertzel's method). */
    private fun tone(clip: ShortArray, at: Int, n: Int, hz: Double): Double {
        val c = 2 * cos(2 * PI * hz / RATE)
        var s1 = 0.0; var s2 = 0.0
        for (i in 0 until n) { val s = clip[at + i] * window[i] + c * s1 - s2; s2 = s1; s1 = s }
        return s1 * s1 + s2 * s2 - c * s1 * s2
    }

    private const val BANDS = 10
    private const val LOW_HZ = 150.0
    private const val HIGH_HZ = 14000.0
    private val window by lazy { DoubleArray(RATE / 50) { 0.5 - 0.5 * cos(2 * PI * it / (RATE / 50 - 1)) } }

    /** The samples of a file made by [wav]. */
    /** The samples of a recording made by this app: plain, mono, 16 bits, [RATE] a second. Empty for any other file. */
    fun samples(wav: ByteArray): ShortArray {
        fun le(at: Int, bytes: Int) = (0 until bytes).sumOf { (wav[at + it].toInt() and 0xFF) shl (8 * it) }
        fun tag(at: Int) = String(wav, at, 4, Charsets.US_ASCII)
        if (wav.size < 12 || tag(0) != "RIFF" || tag(8) != "WAVE") return ShortArray(0)
        var at = 12; var fits = false
        while (at + 8 <= wav.size) {
            val body = at + 8; val size = le(at + 4, 4).takeIf { it >= 0 } ?: return ShortArray(0)
            if (tag(at) == "fmt " && size >= 16 && body + 16 <= wav.size) fits = le(body, 2) == 1 && le(body + 2, 2) == 1 && le(body + 4, 4) == RATE && le(body + 14, 2) == 16
            if (tag(at) == "data") return if (!fits) ShortArray(0) else ShortArray(minOf(size, wav.size - body) / 2) { le(body + 2 * it, 2).toShort() }
            // Parts have an even length. A size past the end of the file ends the search.
            if (size > wav.size - body) break
            at = body + size + size % 2
        }
        return ShortArray(0)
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
