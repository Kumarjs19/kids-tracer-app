package com.example.kidstracer.features.abacus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AbacusEdgeCasesTest {
    @Test fun oneRodCountingFrameIncludesZeroAndItsLastDigit() {
        val abacus = Abacus(AbacusKind.COUNTING_FRAME, rods = 1)

        assertEquals(9, abacus.maxValue)
        abacus.setValue(0)
        assertEquals(0, abacus.value)
        abacus.setValue(9)
        assertEquals(9, abacus.value)
        assertThrows(IllegalArgumentException::class.java) { abacus.setValue(10) }
    }

    @Test fun fourRodSorobanRepresentsTheLargestValueWithAllBeads() {
        val abacus = Abacus(AbacusKind.SOROBAN, rods = 4)
        abacus.setValue(abacus.maxValue)

        assertEquals(9_999, abacus.value)
        for (rod in 0..3) {
            assertEquals(4, abacus.earthUp(rod))
            assertEquals(true, abacus.heavenDown(rod))
        }
    }

    @Test fun abacusRequiresAtLeastOneRod() {
        assertThrows(IllegalArgumentException::class.java) {
            Abacus(AbacusKind.SOROBAN, rods = 0)
        }
    }
}
