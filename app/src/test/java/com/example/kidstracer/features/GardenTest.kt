package com.example.kidstracer.features

import com.example.kidstracer.features.learning.Garden
import org.junit.Assert.*
import org.junit.Test

class GardenTest {
    @Test fun everyStickerAddsOneThingAndNothingElseChanges() {
        assertTrue(Garden.of(0).isEmpty())
        for (n in 1 until Garden.FULL) assertEquals(Garden.of(n), Garden.of(n + 1).dropLast(1))
        assertEquals(5, Garden.of(Garden.FULL).count { it.animal != null })
    }

    @Test fun aFullGardenStartsANewOne() {
        assertEquals(listOf(1, 1, 1, 2, 3), listOf(0, 1, Garden.FULL, Garden.FULL + 1, 2 * Garden.FULL + 1).map(Garden::number))
        assertEquals(1, Garden.of(Garden.FULL + 1).size)
    }

    @Test fun everythingStandsOnTheGroundAndApart() {
        val all = Garden.of(Garden.FULL)
        all.forEach { assertTrue("$it", it.x - it.size / 2 >= -1f && it.x + it.size / 2 <= 102f && it.y in 30f..Garden.HEIGHT && (it.prop == null) != (it.animal == null)) }
        for (i in all.indices) for (j in 0 until i) assertTrue("$i on $j", Math.hypot((all[i].x - all[j].x).toDouble(), (all[i].y - all[j].y).toDouble()) > 8)
    }
}
