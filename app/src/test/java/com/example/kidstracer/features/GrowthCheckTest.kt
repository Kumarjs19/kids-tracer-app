package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.junit.Assert.*
import org.junit.Test

class GrowthCheckTest {
    private class S : KeyValueStore {
        val m = HashMap<String, Any>()
        override fun getString(key: String) = m[key] as? String
        override fun putString(key: String, value: String) { m[key] = value }
        override fun getInt(key: String, default: Int) = m[key] as? Int ?: default
        override fun putInt(key: String, value: Int) { m[key] = value }
        override fun getLong(key: String, default: Long) = m[key] as? Long ?: default
        override fun putLong(key: String, value: Long) { m[key] = value }
        override fun remove(key: String) { m.remove(key) }
    }

    @Test fun theFourSetsAreMadeTheSameWayAndShareNoWord() {
        val f = GrowthCheck.forms
        for (x in f) {
            assertEquals(('a'..'z').toSet(), x.letters.toSet()); assertEquals(26, x.letters.size); assertEquals(10, x.words.size); assertEquals(5, x.madeUp.size); assertEquals(8, x.cards(GrowthPart.NUMBERS).size)
            assertEquals("${x.name}: as many words to read", 40, x.storyWords.size); assertEquals("each short vowel once", "aeiou", x.madeUp.map { it[1] }.joinToString(""))
            assertEquals(f[0].words.map { w -> w.length > 5 }, x.words.map { w -> w.length > 5 })
            assertTrue(x.dots in 6..9)
        }
        assertEquals(40, f.flatMap { it.words }.toSet().size); assertEquals(20, f.flatMap { it.madeUp }.toSet().size); assertEquals(4, f.map { it.letters }.toSet().size)
        assertEquals("The sound at the end of “fox”.", GrowthCheck.hint('x')); for (c in ('a'..'z') - 'x') assertTrue(GrowthCheck.hint(c), "of “$c" in GrowthCheck.hint(c))
        for (p in GrowthPart.values()) assertEquals(1, f.map { it.cards(p).size }.toSet().size)
    }

    @Test fun wordsAMinuteCountOnlyWhatWasReadRight() {
        assertEquals(38, GrowthCheck.perMinute(40, 2, 60_000)); assertEquals(76, GrowthCheck.perMinute(40, 2, 30_000)); assertEquals(0, GrowthCheck.perMinute(0, 0, 60_000))
        assertEquals(0, GrowthCheck.perMinute(3, 5, 60_000)); assertEquals("a slip of the finger is not a record", 480, GrowthCheck.perMinute(40, 0, 10))
    }

    @Test fun checksAreKeptComparedAndSharedWithoutAName() {
        val s = S(); var t = 1_000_000L; val b = GrowthBook(s) { t }; val day = 86_400_000L
        assertTrue(b.due("asha-id")); assertEquals(0, b.next("asha-id"))
        b.add("asha-id", 0, listOf(9, 2, 0, 5, 3), 1); val code = b.code("asha-id"); assertEquals(5, code.length)
        t += 27 * day; assertFalse(b.due("asha-id")); t += day; assertTrue(b.due("asha-id")); assertEquals(1, b.next("asha-id"))
        b.add("asha-id", 1, listOf(17, 6, 2, 21, 5), 30); assertEquals("the code stays", code, b.code("asha-id"))
        val all = GrowthBook(s).all("asha-id"); assertEquals(2, all.size)
        assertEquals("Letter sounds: 9 → 17 of 26", GrowthCheck.line(GrowthPart.LETTERS, all)); assertEquals("Reading aloud: 5 → 21 words a minute", GrowthCheck.line(GrowthPart.READING, all))
        val table = GrowthCheck.table(listOf(Triple(code, "Grade 1, B", all))).lines()
        assertEquals(3, table.size); assertEquals("$code,Grade 1  B,2,B,28,30,17,6,2,21,5", table[2]); assertTrue(table.all { it.split(',').size == 11 }); assertFalse(table.any { "asha" in it })
        repeat(20) { b.add("asha-id", b.next("asha-id"), listOf(20, 7, 3, 30, 6), 40) }
        assertEquals(GrowthBook.KEPT, b.all("asha-id").size); assertEquals("the start stays", 9, b.all("asha-id")[0].letters)
        assertTrue(b.all("ben").isEmpty()); b.forget("asha-id"); assertTrue(b.all("asha-id").isEmpty())
        s.putString("growth_v1_x", "not json"); assertTrue(b.all("x").isEmpty())
    }
}
