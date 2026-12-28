package com.example.kidstracer.features

import com.example.kidstracer.features.arithmetic.HeardStatus
import com.example.kidstracer.features.arithmetic.VoiceAttempt
import com.example.kidstracer.features.arithmetic.VoiceAttemptClassifier
import com.example.kidstracer.features.arithmetic.VoiceAttemptLog
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class LogStore : KeyValueStore {
    val m = mutableMapOf<String, Any>()
    override fun getString(key: String) = m[key] as? String
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getInt(key: String, default: Int) = m[key] as? Int ?: default
    override fun putInt(key: String, value: Int) { m[key] = value }
    override fun getLong(key: String, default: Long) = m[key] as? Long ?: default
    override fun putLong(key: String, value: Long) { m[key] = value }
    override fun remove(key: String) { m.remove(key) }
}

class VoiceAttemptLogTest {
    private fun attempt(i: Int = 0, heard: String = "ಎಲ್ಡು", parsed: Int? = null, status: HeardStatus = HeardStatus.UNPARSED, err: Int? = null) =
        VoiceAttempt(1000L + i, "Samsung S24", "kn-IN", "3 + 4", 7, heard, heard, parsed, status, 420L, err)

    @Test fun classifiesEveryOutcome() {
        assertEquals(HeardStatus.NO_SPEECH, VoiceAttemptClassifier.classify(emptyList(), emptyList(), 7))
        assertEquals(HeardStatus.MATCH, VoiceAttemptClassifier.classify(listOf("six", "seven"), listOf(6, 7), 7))
        assertEquals(HeardStatus.WRONG, VoiceAttemptClassifier.classify(listOf("six"), listOf(6), 7))
        assertEquals(HeardStatus.UNPARSED, VoiceAttemptClassifier.classify(listOf("hello there"), listOf(null), 7))
    }

    @Test fun mismatchesAreStoredWithWhatWasHeard() {
        val log = VoiceAttemptLog(LogStore()).apply { enabled = true }
        log.add(attempt(heard = "sevan", parsed = null))
        log.add(attempt(1, heard = "six", parsed = 6, status = HeardStatus.WRONG))
        val rows = log.all()
        assertEquals(2, rows.size)
        assertEquals("sevan", rows[0].heardTop)
        assertNull(rows[0].parsedTop)
        assertEquals(HeardStatus.WRONG, rows[1].status)
        assertEquals(6, rows[1].parsedTop)
    }

    @Test fun persistsAcrossInstances() {
        val store = LogStore()
        VoiceAttemptLog(store).apply { enabled = true }.add(attempt(err = 7))
        val again = VoiceAttemptLog(store).all()
        assertEquals(1, again.size)
        assertEquals(7, again[0].errorCode)
        assertEquals("ಎಲ್ಡು", again[0].heardTop)
    }

    @Test fun csvQuotesAndHasHeaderAndStatus() {
        val log = VoiceAttemptLog(LogStore()).apply { enabled = true }
        assertTrue(log.toCsv().startsWith("timestamp,device,language,question,expected,heardTop,heardAll,parsedTop,status"))
        log.add(attempt(heard = "say \"seven\"\nplease"))
        val lines = log.toCsv().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[1].contains("\"say \"\"seven\"\" please\""))
        assertTrue(lines[1].contains("UNPARSED"))
    }

    @Test fun cappedAtMaxKeepingNewest() {
        val log = VoiceAttemptLog(LogStore()).apply { enabled = true }
        repeat(VoiceAttemptLog.MAX + 5) { log.add(attempt(it)) }
        val rows = log.all()
        assertEquals(VoiceAttemptLog.MAX, rows.size)
        assertEquals(1005L, rows.first().timestampMs)
    }

    @Test fun clearEmptiesAndCorruptDataIsIgnored() {
        val store = LogStore()
        val log = VoiceAttemptLog(store)
        log.add(attempt())
        log.clear()
        assertEquals(0, log.count())
        store.putString("voice_attempt_log", "not json")
        assertEquals(0, log.count())
    }

    @Test fun nothingIsKeptUntilAParentTurnsItOn() {
        val log = VoiceAttemptLog(LogStore())
        log.add(attempt(err = 7)); assertEquals(0, log.count())
        log.enabled = true; log.add(attempt(err = 7)); assertEquals(1, log.count())
        log.enabled = false; log.add(attempt(err = 7)); assertEquals("turning it off keeps no more", 1, log.count())
    }
}
