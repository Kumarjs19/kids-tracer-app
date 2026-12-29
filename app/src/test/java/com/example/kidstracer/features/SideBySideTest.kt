package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import org.junit.Assert.*
import org.junit.Test

class SideBySideTest {
    private fun q(kind: StepKind, options: List<String>, said: List<String> = emptyList()) = Question(kind, "?", "", options, 0, "h", "e", said = said)

    @Test fun theExtraDotsOfTheBiggerNumberAreMarked() {
        val more = SideBySide.of(q(StepKind.COUNT, listOf("7", "9")), 1)!!
        assertEquals(9, more.picked.text.count { it == '●' }); assertEquals(2, more.picked.differs.count { it == '●' })
        assertEquals(7, more.answer.text.count { it == '●' }); assertEquals("", more.answer.differs)
        val fewer = SideBySide.of(q(StepKind.SUM, listOf("12", "0")), 1)!!
        assertEquals("", fewer.picked.text); assertEquals(12, fewer.answer.differs.count { it == '●' })
        assertTrue(fewer.answer.text.split("\n").all { row -> row.count { it == '●' } <= 10 })
    }

    @Test fun onlyTheLettersThatDifferAreMarked() {
        val read = SideBySide.of(q(StepKind.READ, listOf("🐱", "🧢"), listOf("cat", "cap")), 1)!!
        assertEquals("p", read.picked.differs); assertEquals("t", read.answer.differs); assertEquals("cat", read.answer.text)
        val find = SideBySide.of(q(StepKind.FIND, listOf("b", "d")), 1)!!
        assertEquals("d" to "b", find.picked.text to find.answer.text)
    }

    @Test fun nothingIsShownWhenThereIsNothingToLineUp() {
        assertNull("the right answer", SideBySide.of(q(StepKind.COUNT, listOf("7", "9")), 0))
        assertNull(SideBySide.of(q(StepKind.SUM, listOf("70", "90")), 1))
        assertNull(SideBySide.of(q(StepKind.SENTENCE, listOf("the cat is on the bed", "the hen is in the bin")), 1))
        assertNull("sorting has facts instead", SideBySide.of(q(StepKind.SORT, listOf("🐱", "🚗"), listOf("cat", "car")), 1))
        assertNull(SideBySide.of(q(StepKind.PLACE, listOf("on land", "in water")), 1))
    }
}
