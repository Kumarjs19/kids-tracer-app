package com.example.kidstracer.features.voice

import com.example.kidstracer.features.voice.data.NumberParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberParserTest {
    @Test fun digits() { assertEquals(4, NumberParser.parse("4")); assertEquals(10, NumberParser.parse("it is 10")) }
    @Test fun kannadaDigits() { assertEquals(3, NumberParser.parse("೩")); assertEquals(7, NumberParser.parse("೭")) }
    @Test fun englishWords() { assertEquals(5, NumberParser.parse("Five")); assertEquals(8, NumberParser.parse("eight")) }
    @Test fun kannadaWords() {
        assertEquals(4, NumberParser.parse("ನಾಲ್ಕು")); assertEquals(2, NumberParser.parse("ಎರಡು"))
        assertEquals(9, NumberParser.parse("ಒಂಬತ್ತು")); assertEquals(0, NumberParser.parse("ಸೊನ್ನೆ"))
    }
    @Test fun noNumber() { assertNull(NumberParser.parse("hello")); assertNull(NumberParser.parse("")) }
}
