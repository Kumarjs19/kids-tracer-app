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

    // ---- from the real pilot log (Samsung S24 Ultra) ----
    @Test fun pilotLogKannadaForms() {
        assertEquals(2, NumberParser.parse("ಎಲ್ಡು")); assertEquals(2, NumberParser.parse("ಎಲ್ದು")); assertEquals(2, NumberParser.parse("ಎರ್ಡು"))
        assertEquals(4, NumberParser.parse("ನಾಲಕ್ಕು")); assertEquals(4, NumberParser.parse("ನಾಕು")); assertEquals(4, NumberParser.parse("ಬೇರೆ ನಾಕು"))
        assertEquals(5, NumberParser.parse("ಫೈವ್")); assertEquals(7, NumberParser.parse("ಸೆವೆನ್")); assertEquals(4, NumberParser.parse("ಫೋರ್"))
        assertEquals(7, NumberParser.parse("ಯೋಳು"))
        assertNull(NumberParser.parse("ಹೇಳು")); assertNull(NumberParser.parse("ನಾರು"))
    }
    @Test fun repeatedAnswerCountsOnce() {
        assertEquals(6, NumberParser.parse("ಆರು ಆರು ಆರು")); assertEquals(4, NumberParser.parse("4 4"))
    }
    @Test fun biggerNumbersForMultiplication() {
        assertEquals(144, NumberParser.parse("144")); assertEquals(50, NumberParser.parse("fifty"))
        assertEquals(21, NumberParser.parse("twenty one")); assertEquals(21, NumberParser.parse("twenty-one"))
        assertEquals(105, NumberParser.parse("one hundred and five")); assertEquals(100, NumberParser.parse("hundred"))
        assertEquals(99, NumberParser.parse("ninety nine")); assertEquals(12, NumberParser.parse("twelve"))
    }
    @Test fun kannadaTens() {
        assertEquals(20, NumberParser.parse("ಇಪ್ಪತ್ತು")); assertEquals(25, NumberParser.parse("ಇಪ್ಪತ್ತೈದು"))
        assertEquals(21, NumberParser.parse("ಇಪ್ಪತ್ತೊಂದು")); assertEquals(36, NumberParser.parse("ಮೂವತ್ತಾರು"))
        assertEquals(12, NumberParser.parse("ಹನ್ನೆರಡು")); assertEquals(19, NumberParser.parse("ಹತ್ತೊಂಬತ್ತು")); assertEquals(10, NumberParser.parse("ಹತ್ತು"))
        assertEquals(100, NumberParser.parse("ನೂರು"))
    }
    @Test fun twoNumberWordsInARowKeepsTheFirst() {
        assertEquals(4, NumberParser.parse("four four"))
    }
}
