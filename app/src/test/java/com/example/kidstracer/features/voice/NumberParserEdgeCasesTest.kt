package com.example.kidstracer.features.voice

import com.example.kidstracer.features.voice.data.NumberParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberParserEdgeCasesTest {
    @Test fun parsesTheLargestSupportedDigitValue() {
        assertEquals(9999, NumberParser.parse("9999"))
        assertEquals(9999, NumberParser.parse("೯೯೯೯"))
    }

    @Test fun rejectsDigitValuesAboveTheSupportedRange() {
        assertNull(NumberParser.parse("10000"))
        assertNull(NumberParser.parse("೯೯೯೯೯"))
    }

    @Test fun leadingZeroesDoNotMakeAnOtherwiseValidValueTooLarge() {
        assertEquals(5, NumberParser.parse("00005"))
        assertEquals(5, NumberParser.parse("೦೦೦೦೫"))
    }
}
