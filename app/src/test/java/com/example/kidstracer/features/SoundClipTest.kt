package com.example.kidstracer.features

import com.example.kidstracer.features.learning.PhonemeKind
import com.example.kidstracer.features.learning.SoundClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.sin

class SoundClipTest {
    private val rate = SoundClip.RATE
    private fun quiet(ms: Int) = ShortArray(rate * ms / 1000) { (it % 7 - 3).toShort() }
    private fun tone(ms: Int, size: Int = 6000) = ShortArray(rate * ms / 1000) { (sin(it * 0.1) * size).toInt().toShort() }

    @Test fun silenceIsCutFromBothEndsAndLoudnessIsEvened() {
        val clip = SoundClip.tidy(quiet(600) + tone(150) + quiet(900))!!
        assertTrue("${SoundClip.millis(clip)} ms", SoundClip.millis(clip) in 150..210)
        assertTrue(clip.maxOf { abs(it.toInt()) } in 24000..26000)
        assertEquals("no click at the start", 0, clip.first().toInt()); assertEquals(0, clip.last().toInt())
    }

    @Test fun nothingHeardIsNotSaved() {
        assertNull(SoundClip.tidy(ShortArray(0))); assertNull(SoundClip.tidy(ShortArray(rate))); assertNull(SoundClip.tidy(quiet(500)))
    }

    @Test fun adviceMatchesTheKindOfSound() {
        assertTrue(SoundClip.advice(PhonemeKind.STOP, 400)!!.contains("uh")); assertNull(SoundClip.advice(PhonemeKind.STOP, 120))
        assertNotNull(SoundClip.advice(PhonemeKind.HOLD, 100)); assertNull(SoundClip.advice(PhonemeKind.HOLD, 900))
        assertNull(SoundClip.advice(PhonemeKind.VOWEL, 300)); assertNotNull(SoundClip.advice(PhonemeKind.GLIDE, 1200))
    }

    @Test fun theFileIsARealWav() {
        val clip = tone(100)
        AudioSystem.getAudioInputStream(ByteArrayInputStream(SoundClip.wav(clip))).use { a ->
            assertEquals(rate.toFloat(), a.format.sampleRate, 0f); assertEquals(1, a.format.channels); assertEquals(16, a.format.sampleSizeInBits)
            assertEquals(clip.size.toLong(), a.frameLength)
            val b = a.readBytes()
            assertEquals(clip[50], ((b[100].toInt() and 0xFF) or (b[101].toInt() shl 8)).toShort())
        }
    }
}
