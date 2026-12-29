package com.example.kidstracer.features.arithmetic

import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ArithmeticEngineEdgeCasesTest {
    @Test fun generatorRejectsAnEmptyOperationSet() {
        assertThrows(IllegalArgumentException::class.java) {
            QuestionGenerator().next(emptySet(), Level.L1)
        }
    }

    @Test fun restoreRejectsANegativeQuestionIndex() {
        val invalidState = IntArray(8 + 2 * Op.values().size).apply {
            this[0] = 1 shl Op.ADD.ordinal
            this[1] = Level.L1.ordinal
            this[2] = 3
            this[3] = -1
            this[4] = 0
            this[5] = 1
            this[6] = Op.ADD.ordinal
            this[7] = 1
        }

        assertNull(QuizSession.of(invalidState))
    }
}
