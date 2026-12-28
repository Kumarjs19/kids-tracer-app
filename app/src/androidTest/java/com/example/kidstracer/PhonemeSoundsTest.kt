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

    @After fun clean() = sounds.delete("b")

    @Test fun lessonsUseARecordingOnlyAfterAnAdultChecksIt() {
        sounds.save("b", wav)
        assertTrue(sounds.recordedHere("b")); assertFalse("not checked yet", sounds.has("b"))
        sounds.confirm("b"); assertTrue(sounds.has("b"))
        sounds.save("b", wav); assertFalse("a new recording is checked again", sounds.has("b"))
        sounds.confirm("b"); sounds.delete("b"); assertFalse(sounds.has("b"))
        sounds.confirm("b"); assertFalse("nothing to confirm", sounds.has("b"))
    }
}
