package com.example.kidstracer.features.mathteacher

import com.example.kidstracer.features.mathteacher.data.AnswerKind
import com.example.kidstracer.features.mathteacher.data.AnswerValidator
import com.example.kidstracer.features.mathteacher.data.MathAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerValidatorTest {
    private fun ans(expr: String?, result: Int?, rem: Int? = null, kind: AnswerKind = AnswerKind.ANSWER) =
        MathAnswer(kind, "spoken", "", expr, result, rem, emptyList(), expr, "rules")

    @Test fun basicOperations() {
        assertEquals(8L, AnswerValidator.evaluate("5+3")?.result)
        assertEquals(6L, AnswerValidator.evaluate("10-4")?.result)
        assertEquals(12L, AnswerValidator.evaluate("3*4")?.result)
        assertEquals(4L, AnswerValidator.evaluate("12/3")?.result)
        assertEquals(10L, AnswerValidator.evaluate("(2+3)*2")?.result)
        assertEquals(14L, AnswerValidator.evaluate("2+3*4")?.result) // precedence
    }

    @Test fun divisionRemainderOnlyAtTopLevel() {
        val v = AnswerValidator.evaluate("7/2")!!
        assertEquals(3L, v.result); assertEquals(1L, v.remainder)
        assertNull(AnswerValidator.evaluate("7/2+1"))
        assertNull(AnswerValidator.evaluate("(7/2)*2"))
    }

    @Test fun rejectsBadInput() {
        assertNull(AnswerValidator.evaluate("3-5"))      // negative
        assertNull(AnswerValidator.evaluate("4/0"))
        assertNull(AnswerValidator.evaluate("5+"))
        assertNull(AnswerValidator.evaluate("abc"))
        assertNull(AnswerValidator.evaluate("(5+3"))
        assertNull(AnswerValidator.evaluate(""))
        assertNull(AnswerValidator.evaluate("5 + 3 )"))
    }

    @Test fun acceptsMatchingAnswer() {
        assertTrue(AnswerValidator.check(ans("5+3", 8)))
        assertTrue(AnswerValidator.check(ans("7/2", 3, 1)))
    }

    @Test fun rejectsWrongAnswerFromServer() {
        assertFalse(AnswerValidator.check(ans("5+3", 9)))
        assertFalse(AnswerValidator.check(ans("7/2", 3, null)))   // missing remainder
        assertFalse(AnswerValidator.check(ans("5+3", null)))
        assertFalse(AnswerValidator.check(ans(null, 8)))
        assertFalse(AnswerValidator.check(ans("3-5", 2)))
    }

    @Test fun nonAnswerKindsNeedNoMath() {
        assertTrue(AnswerValidator.check(ans(null, null, kind = AnswerKind.REDIRECT)))
        assertTrue(AnswerValidator.check(ans(null, null, kind = AnswerKind.NUMBER)))
    }
}
