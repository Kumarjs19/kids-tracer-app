package com.example.kidstracer.features.voice

import com.example.kidstracer.features.mathteacher.data.HeldChanges
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.voice.data.ListenWay
import com.example.kidstracer.features.voice.data.ListenWays
import com.example.kidstracer.features.voice.data.OnlineVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineVoiceTest {
    private object Nothing : KeyValueStore {
        override fun getString(key: String): String? = null
        override fun putString(key: String, value: String) = Unit
        override fun getInt(key: String, default: Int) = default
        override fun putInt(key: String, value: Int) = Unit
        override fun getLong(key: String, default: Long) = default
        override fun putLong(key: String, value: Long) = Unit
        override fun remove(key: String) = Unit
    }
    private val english = listOf("en-IN", "en-US", "en-GB")

    @Test fun offUntilAGrownUpTurnsItOn() {
        val v = OnlineVoice(HeldChanges(Nothing))
        assertFalse(v.allowed); v.allowed = true; assertTrue(v.allowed); v.allowed = false; assertFalse(v.allowed)
    }

    @Test fun withoutPermissionTheSpeechAppIsNeverTried() {
        for (own in listOf(true, false)) for (offline in listOf(true, false)) for (gone in 0..english.size) {
            val ways = ListenWays.plan(english, own, false, offline) { it.tag in english.take(gone) }
            assertTrue("$own $offline $gone: $ways", ways.all { it.onDevice })
            assertEquals(own && gone < english.size, ways.isNotEmpty())
        }
    }

    @Test fun withPermissionThePhoneItselfStillComesFirst() {
        assertEquals(
            listOf(ListenWay("en-IN", true), ListenWay("en-US", true), ListenWay("en-IN", false), ListenWay("en-US", false), ListenWay("en-GB", false)),
            ListenWays.plan(english, true, true, true) { false },
        )
        assertEquals(listOf(ListenWay("kn-IN", false)), ListenWays.plan(listOf("kn-IN"), true, true, true) { it.onDevice })
        assertEquals(listOf(ListenWay("kn-IN", false)), ListenWays.plan(listOf("kn-IN"), false, true, true) { false })
    }

    @Test fun aGrownUpIsAskedForOnlyWhenPermissionWouldHelp() {
        for (e in listOf(OnlineVoice.NOT_ALLOWED, 12, 13)) { assertTrue(OnlineVoice.wouldHelp(false, e)); assertFalse(OnlineVoice.wouldHelp(true, e)) }
        for (e in listOf(null, 6, 7, 8, 9)) assertFalse("$e", OnlineVoice.wouldHelp(false, e))
    }
}
