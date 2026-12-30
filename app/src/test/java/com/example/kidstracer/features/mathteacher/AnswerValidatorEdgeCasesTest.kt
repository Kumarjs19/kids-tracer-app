package com.example.kidstracer.features.mathteacher

import com.example.kidstracer.features.mathteacher.data.AnswerValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnswerValidatorEdgeCasesTest {
    @Test fun acceptsLargestSupportedOperandsButRejectsTenDigitOperands() {
        assertEquals(999_999_998_000_000_001L, AnswerValidator.evaluate("999999999*999999999")?.result)
        assertNull(AnswerValidator.evaluate("1000000000"))
    }

    @Test fun zeroAndLeadingZeroOperandsKeepTheirWholeNumberMeaning() {
        assertEquals(0L, AnswerValidator.evaluate("000000000+0")?.result)
        assertEquals(1L, AnswerValidator.evaluate("000000001")?.result)
    }
}
