package com.example.kidstracer.features

import com.example.kidstracer.features.learning.Content
import com.example.kidstracer.features.learning.Phoneme
import com.example.kidstracer.features.learning.PhonemeKind
import com.example.kidstracer.features.learning.SoundClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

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

    /** A buzz like a voice: many harmonics, some of them stronger, as the mouth makes them. */
    private fun voice(ms: Int, strong: Int) = ShortArray(rate * ms / 1000) { i -> (1..40).sumOf { h -> sin(2 * PI * 120 * h * i / rate) * (if (abs(h * 120 - strong) < 200) 3000 else 60) }.toInt().coerceIn(-32000, 32000).toShort() }
    private fun hiss(ms: Int) = Random(3).let { r -> var last = 0; ShortArray(rate * ms / 1000) { val x = r.nextInt(-9000, 9000); val y = x - last; last = x; y.toShort() } }
    private fun concern(k: PhonemeKind, clip: ShortArray) = SoundClip.concern(Phoneme(if (k == PhonemeKind.STOP) "t" else "s", "s", k, "sun", "g"), SoundClip.tidy(clip)!!)

    @Test fun oneSteadySoundIsAccepted() {
        assertNull(concern(PhonemeKind.HOLD, hiss(1000))); assertNull(concern(PhonemeKind.HOLD, voice(900, 300)))
        assertNull(concern(PhonemeKind.VOWEL, voice(450, 800))); assertNull(concern(PhonemeKind.STOP, hiss(90))); assertNull(concern(PhonemeKind.GLIDE, voice(150, 500)))
    }

    @Test fun aWholeWordIsNoticed() {
        val sun = hiss(250) + voice(250, 900) + voice(200, 250)
        for (k in PhonemeKind.values()) assertTrue("$k", concern(k, sun)!!.contains("whole word \"sun\""))
        assertTrue("a held sound that is too short", concern(PhonemeKind.HOLD, hiss(300))!!.startsWith("Too short"))
    }

    @Test fun aQuickSoundIsCutOutOfWhatWasSaid() {
        val puff = hiss(80).map { (it / 4).toShort() }.toShortArray()
        val t = SoundClip.quick(SoundClip.tidy(puff + voice(400, 800))!!, voiced = false)
        assertTrue("only the puff of \"tah\": ${SoundClip.millis(t)} ms", SoundClip.millis(t) in 60..110)
        assertNull(SoundClip.concern(Phoneme("t", "t", PhonemeKind.STOP, "tiger", "g"), t))
        val noPuff = SoundClip.quick(SoundClip.tidy(hiss(10) + voice(400, 800))!!, voiced = false)
        assertTrue(SoundClip.concern(Phoneme("t", "t", PhonemeKind.STOP, "tiger", "g"), noPuff)!!.contains("Whisper"))
        val b = SoundClip.quick(SoundClip.tidy(voice(60, 200).map { (it / 4).toShort() }.toShortArray() + voice(500, 700))!!, voiced = true)
        assertTrue("${SoundClip.millis(b)} ms", SoundClip.millis(b) in 80..150)
        assertNull(SoundClip.concern(Phoneme("b", "b", PhonemeKind.STOP, "ball", "g"), b)); assertEquals(0, b.last().toInt())
    }

    @Test fun aHeldSoundIsFoundInsideTheNameOfItsLetter() {
        fun half(x: ShortArray) = x.map { (it / 2).toShort() }.toShortArray()
        for ((id, name) in listOf("m" to voice(250, 900) + half(voice(200, 200)), "s" to voice(250, 900) + half(hiss(200)))) {
            val p = Phoneme(id, id, PhonemeKind.HOLD, "word", "g"); val before = SoundClip.tidy(name)!!
            assertNotNull(id, SoundClip.concern(p, before))
            val after = SoundClip.cut(p, before)
            assertNull(id, SoundClip.concern(p, after)); assertEquals(id, 700, SoundClip.millis(after)); assertTrue(after.maxOf { abs(it.toInt()) } in 24000..26000)
        }
        val word = SoundClip.tidy(voice(400, 900))!!
        val fish = SoundClip.tidy(hiss(120) + voice(150, 900) + hiss(200))!!
        assertArrayEquals("which of the two is not known", fish, SoundClip.cut(Phoneme("f", "f", PhonemeKind.HOLD, "fish", "g"), fish))
        assertArrayEquals("nothing to find", word, SoundClip.cut(Phoneme("m", "m", PhonemeKind.HOLD, "mango", "g"), word))
    }

    @Test fun anyRecordingShippedWithTheAppHoldsOneSound() {
        val assets = listOf("src/main/assets", "app/src/main/assets").map { File(it) }.first { it.exists() }
        val known = Content.parse(File(assets, "learning_journeys.json").readText()).phonemes.associateBy { it.id }
        val files = File(assets, "phonemes").listFiles().orEmpty()   // none at the moment
        for (f in files) {
            val p = known.getValue(f.name.removeSuffix(".wav")); val clip = SoundClip.samples(f.readBytes())
            assertNull(f.name, SoundClip.concern(p, clip)); assertArrayEquals("made by the app, nothing added", SoundClip.wav(clip), f.readBytes())
        }
    }

    @Test fun theNameOfAVowelIsNoticed() {
        fun said(id: String, strong: Int) = SoundClip.concern(Phoneme(id, id, PhonemeKind.VOWEL, "orange", "g"), SoundClip.tidy(voice(300, strong))!!)
        assertTrue(said("o", 300)!!.contains("name of the letter")); assertNull(said("o", 750)); assertNull("a short i is low", said("i", 300))
    }

    @Test fun aFileThatIsNotOurKindOfRecordingGivesNothing() {
        val good = SoundClip.wav(hiss(50))
        fun with(at: Int, b: Int) = good.copyOf().also { it[at] = b.toByte() }
        for ((why, f) in mapOf("empty" to ByteArray(0), "short" to good.copyOf(20), "not RIFF" to with(0, 'X'.code), "not WAVE" to with(8, 'X'.code),
            "not PCM" to with(20, 3), "stereo" to with(22, 2), "other rate" to with(25, 1), "8 bit" to with(34, 8), "bad size" to with(19, 0x7F), "noise" to ByteArray(500) { it.toByte() }))
            assertEquals(why, 0, SoundClip.samples(f).size)
        // Another part before the sound, as some recorders write, and a file cut off in the middle.
        val extra = good.copyOf(36) + "LIST".toByteArray() + byteArrayOf(3, 0, 0, 0, 1, 2, 3, 0) + good.copyOfRange(36, good.size)
        assertArrayEquals(hiss(50), SoundClip.samples(extra))
        assertEquals(100, SoundClip.samples(good.copyOf(44 + 200)).size)
    }

    @Test fun aSavedFileGivesItsSamplesBack() { val c = hiss(50); assertArrayEquals(c, SoundClip.samples(SoundClip.wav(c))) }

    @Test fun theFileIsARealWav() {
        val clip = tone(100)
        val wav = SoundClip.wav(clip)
        val b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        fun tag(at: Int) = String(wav, at, 4, Charsets.US_ASCII)
        assertEquals(listOf("RIFF", "WAVE", "fmt ", "data"), listOf(0, 8, 12, 36).map(::tag))
        assertEquals(wav.size - 8, b.getInt(4)); assertEquals(16, b.getInt(16))
        assertEquals("PCM", 1, b.getShort(20).toInt()); assertEquals("mono", 1, b.getShort(22).toInt())
        assertEquals(rate, b.getInt(24)); assertEquals(rate * 2, b.getInt(28))
        assertEquals(2, b.getShort(32).toInt()); assertEquals(16, b.getShort(34).toInt())
        assertEquals(clip.size * 2, b.getInt(40)); assertEquals(44 + clip.size * 2, wav.size)
        assertEquals(clip[50], b.getShort(44 + 100))
    }
}
