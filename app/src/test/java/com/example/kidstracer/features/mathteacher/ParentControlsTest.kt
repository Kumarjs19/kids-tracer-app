package com.example.kidstracer.features.mathteacher

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.mathteacher.data.GrownUpCheck
import com.example.kidstracer.features.mathteacher.data.MathTeacherSwitch
import com.example.kidstracer.features.mathteacher.data.ParentPin
import com.example.kidstracer.features.mathteacher.data.UsageLimiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeStore : KeyValueStore {
    val m = mutableMapOf<String, Any>()
    override fun getString(key: String) = m[key] as String?
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getInt(key: String, default: Int) = (m[key] as Int?) ?: default
    override fun putInt(key: String, value: Int) { m[key] = value }
    override fun getLong(key: String, default: Long) = (m[key] as Long?) ?: default
    override fun putLong(key: String, value: Long) { m[key] = value }
    override fun remove(key: String) { m.remove(key) }
}

class UsageLimiterTest {
    @Test fun countsAndBlocksAtLimit() {
        val l = UsageLimiter(FakeStore()) { "2026-12-27" }
        l.dailyLimit = 3
        repeat(3) { assertTrue(l.canAsk()); l.record() }
        assertFalse(l.canAsk()); assertEquals(0, l.remaining)
    }

    @Test fun resetsOnNewDay() {
        var day = "2026-12-27"
        val l = UsageLimiter(FakeStore()) { day }
        l.dailyLimit = 2
        l.record(); l.record(); assertFalse(l.canAsk())
        day = "2026-12-28"
        assertTrue(l.canAsk()); assertEquals(2, l.remaining)
    }

    @Test fun zeroLimitSwitchesOff() {
        val l = UsageLimiter(FakeStore()) { "d" }
        l.dailyLimit = 0
        assertFalse(l.canAsk())
    }

    @Test fun limitIsClamped() {
        val l = UsageLimiter(FakeStore()) { "d" }
        l.dailyLimit = 9999; assertEquals(UsageLimiter.MAX_LIMIT, l.dailyLimit)
        l.dailyLimit = -4; assertEquals(0, l.dailyLimit)
    }

    @Test fun resetToday() {
        val l = UsageLimiter(FakeStore()) { "d" }
        l.record(); l.record(); l.resetToday(); assertEquals(0, l.used)
    }
}

class ParentPinTest {
    @Test fun theDeskCanHaveItsOwnPin() {
        val s = FakeStore(); var t = 1_000L
        val parent = ParentPin(s, { t }); val teacher = ParentPin(s, { t }, place = ParentPin.TEACHER)
        parent.set("1234"); assertTrue("one PIN for both at first", ParentPin.ofDesk(teacher, parent).verify("1234"))
        teacher.set("5678"); val desk = ParentPin.ofDesk(teacher, parent)
        assertFalse(desk.verify("1234")); assertTrue(desk.verify("5678")); assertFalse(parent.verify("5678")); assertTrue(parent.verify("1234"))
        repeat(ParentPin.MAX_FAILS) { teacher.verify("0000") }
        assertTrue(teacher.lockedForMs() > 0); assertEquals("a locked desk does not lock out the parents", 0L, parent.lockedForMs())
        teacher.requestReset(); assertNull(parent.resetWaitMs())
        teacher.clear(); assertTrue(ParentPin.ofDesk(teacher, parent).verify("1234"))
    }
    @Test fun theMathsTeacherIsOffAtFirst() {
        val s = FakeStore(); assertFalse(MathTeacherSwitch(s).on); MathTeacherSwitch(s).on = true; assertTrue(MathTeacherSwitch(s).on)
    }
    @Test fun setAndVerify() {
        val p = ParentPin(FakeStore(), { 0L })
        assertFalse(p.isSet())
        assertTrue(p.set("4821")); assertTrue(p.isSet())
        assertTrue(p.verify("4821")); assertFalse(p.verify("1234"))
    }

    @Test fun rejectsInvalidPins() {
        val p = ParentPin(FakeStore(), { 0L })
        assertFalse(p.set("123")); assertFalse(p.set("12345")); assertFalse(p.set("12a4")); assertFalse(p.isSet())
    }

    @Test fun pinIsNotStoredInPlainText() {
        val s = FakeStore(); val p = ParentPin(s, { 0L })
        p.set("4821")
        assertTrue(s.m.values.none { it == "4821" || (it is String && it.contains("4821")) })
    }

    @Test fun locksAfterFiveWrongTriesThenRecovers() {
        var t = 0L
        val p = ParentPin(FakeStore(), { t })
        p.set("4821")
        repeat(5) { assertFalse(p.verify("0000")) }
        assertTrue(p.lockedForMs() > 0)
        assertFalse(p.verify("4821"))            // correct PIN refused while locked
        t += ParentPin.LOCK_MS + 1
        assertTrue(p.verify("4821"))
    }

    @Test fun aForgottenPinCanBeReplacedOnlyAfterAWait() {
        var t = 1_000L
        val p = ParentPin(FakeStore(), { t })
        assertTrue(p.set("1234")); assertNull(p.resetWaitMs()); assertFalse(p.finishReset())
        p.requestReset(); assertFalse("not at once", p.finishReset())
        t += ParentPin.RESET_WAIT_MS / 2; p.requestReset()
        assertEquals("asking again does not move the date", ParentPin.RESET_WAIT_MS / 2, p.resetWaitMs())
        t += ParentPin.RESET_WAIT_MS / 2
        assertTrue(p.finishReset()); assertFalse(p.isSet()); assertTrue(p.set("5678")); assertNull(p.resetWaitMs())
    }

    @Test fun theClockOfThePhoneDoesNotEndAWait() {
        var clock = 1_000L; var up = 500L; var start = 7
        val p = ParentPin(FakeStore(), { clock }, upMs = { up }, start = { start })
        p.set("4821"); repeat(5) { p.verify("0000") }
        clock += 25 * 60 * 60 * 1000L; up += 1_000; assertEquals(ParentPin.LOCK_MS - 1_000, p.lockedForMs())
        up += ParentPin.LOCK_MS; assertEquals(0L, p.lockedForMs())
        p.requestReset(); clock += 25 * 60 * 60 * 1000L; assertFalse(p.finishReset())
        clock -= 50 * 60 * 60 * 1000L; assertEquals("set back, it does not get longer", ParentPin.RESET_WAIT_MS, p.resetWaitMs())
        // Started again, only the clock is left to go by.
        start = 8; up = 0; clock += 25 * 60 * 60 * 1000L + ParentPin.RESET_WAIT_MS * 2; assertTrue(p.finishReset())
    }

    @Test fun usingTheOldPinCancelsAReset() {
        var t = 1_000L
        val p = ParentPin(FakeStore(), { t })
        p.set("1234"); p.requestReset(); assertTrue(p.verify("1234")); assertNull(p.resetWaitMs())
        t += ParentPin.RESET_WAIT_MS * 2; assertFalse(p.finishReset()); assertTrue(p.verify("1234"))
    }

    @Test fun theGrownUpSumIsBeyondWhatTheAppTeaches() {
        repeat(200) {
            val c = GrownUpCheck.next(kotlin.random.Random(it))
            assertTrue(c.question, c.a > 12 && c.b > 5); assertTrue(c.passes(" ${c.a * c.b} ")); assertFalse(c.passes("${c.a * c.b + 1}")); assertFalse(c.passes(""))
        }
    }
}
