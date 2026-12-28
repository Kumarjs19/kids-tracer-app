package com.example.kidstracer

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kidstracer.features.learning.PhonemeSounds
import com.example.kidstracer.features.learning.SoundClip
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhonemeSoundsTest {
    private val sounds = PhonemeSounds(InstrumentationRegistry.getInstrumentation().targetContext)
    private val wav = SoundClip.wav(ShortArray(4410) { (it % 100 * 100).toShort() })

    @After fun clean() = sounds.delete("z")

    @Test fun theSoundsInTheAppCanBeOpened() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for (id in listOf("a", "b", "d", "e", "g", "i", "k", "m", "n", "o", "s", "t", "u")) {
            assertTrue(id, sounds.has(id))
            context.assets.openFd("phonemes/$id.wav").use { assertTrue(id, it.length > 1000) }   // fails if the file was compressed
        }
    }

    @Test fun lessonsUseARecordingOnlyAfterAnAdultChecksIt() {
        sounds.save("z", wav)
        assertTrue(sounds.recordedHere("z")); assertFalse("not checked yet", sounds.has("z"))
        sounds.confirm("z"); assertTrue(sounds.has("z"))
        sounds.save("z", wav); assertFalse("a new recording is checked again", sounds.has("z"))
        sounds.confirm("z"); sounds.delete("z"); assertFalse(sounds.has("z"))
        sounds.confirm("z"); assertFalse("nothing to confirm", sounds.has("z"))
    }
}
