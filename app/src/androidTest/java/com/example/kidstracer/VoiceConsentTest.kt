package com.example.kidstracer

import android.content.Context
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.voice.data.OnlineVoice
import com.example.kidstracer.features.voice.ui.OnlineVoiceSwitch
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The grown-up's switch for listening over the internet. Which recogniser is tried is covered by the unit tests. */
@RunWith(AndroidJUnit4::class)
class VoiceConsentTest {
    @get:Rule val ui = createComposeRule()
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val voice = OnlineVoice(SharedPrefsStore(context))
    @Before fun start() = clean()
    @After fun stop() = clean()
    private fun clean() { SharedPrefsStore(context).remove(OnlineVoice.KEY) }

    @Test fun onlineListeningStartsOffAndIsKept() {
        ui.setContent { OnlineVoiceSwitch() }
        assertFalse(voice.allowed)
        ui.onNodeWithText("Online listening is off", substring = true).assertIsOff().performClick()
        assertTrue(voice.allowed)
        ui.onNodeWithText("Online listening is on", substring = true).assertIsOn().performClick()
        assertFalse(voice.allowed)
    }
}
