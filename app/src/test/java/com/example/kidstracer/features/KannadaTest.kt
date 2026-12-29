package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.random.Random

class KannadaTest {
    private val kannada = Kannada.parse(listOf("src/main/assets/kannada.json", "app/src/main/assets/kannada.json").map(::File).first { it.exists() }.readText())
    private val day = MasteryTracker.DAY_MS

    @Test fun theContentIsWholeAndStillADraft() {
        assertEquals(emptyList<String>(), kannada.problems())
        assertEquals(ContentReview.DRAFT, kannada.review)
        val letters = kannada.items.filter { it.kind == KnKind.LETTER }.map { it.symbol }
        assertEquals("ಅ ಆ ಇ ಈ ಉ ಊ ಋ ಎ ಏ ಐ ಒ ಓ ಔ ಅಂ ಕ ಖ ಗ ಘ ಚ ಛ ಜ ಝ ಟ ಠ ಡ ಢ ಣ ತ ಥ ದ ಧ ನ ಪ ಫ ಬ ಭ ಮ ಯ ರ ಲ ವ ಶ ಷ ಸ ಹ ಳ ಅಃ ಙ ಞ".split(" "), letters)
        assertEquals((1..10).toList(), kannada.items.filter { it.kind == KnKind.NUMBER }.map { it.count })
    }

    /** A word may only use letters and signs that were taught before it. */
    @Test fun wordsToReadUseOnlyWhatWasTaught() {
        val taught = HashSet<Char>()
        kannada.sets.forEach { s ->
            s.items.forEach { i -> if (i.kind == KnKind.LETTER) taught += i.symbol.last(); if (i.kind == KnKind.SIGN) taught += i.sign.single() }
            s.items.filter { it.kind == KnKind.WORD }.forEach { w -> assertEquals(w.word, emptySet<Char>(), w.word.toSet() - taught) }
        }
    }

    @Test fun everyQuestionHasThreeAnswersAndOnlyOneFits() {
        repeat(20) { seed ->
            kannada.sets.forEach { s ->
                kannada.lesson(s, emptyList(), Random(seed)).filter { it.options.isNotEmpty() }.forEach { p ->
                    assertEquals("${p.item.id} ${p.step} ${p.options}", 3, p.options.distinct().size)
                    assertEquals(1, p.options.count { it == p.right })
                    if (p.step == KnStep.PICTURE && p.item.kind in listOf(KnKind.LETTER, KnKind.SIGN)) p.options.filter { it != p.right }.forEach { assertFalse("$it is in ${p.item.word}", it in p.item.word) }
                }
            }
        }
    }

    @Test fun theGapHidesTheLetterWithItsSigns() {
        fun gap(id: String) = kannada.items.first { it.id == id }.gap
        assertEquals("＿ನೆ", gap("kn:vowels-1:ಆ")); assertEquals("＿ಪಿ", gap("kn:tta:ಟ")); assertEquals("ಕ＿", gap("kn:ta:ಥ"))
        assertEquals("＿ಗಿ", gap("kn:vowels-4:ಅಂ")); assertEquals("ಮ＿", gap("kn:signs-2:ನೆ"))
        kannada.items.filter { it.kind == KnKind.LETTER || it.kind == KnKind.SIGN }.forEach { assertFalse(it.id, it.symbol in it.gap) }
    }

    /** No answer, right or wrong, may use a letter or sign from a later lesson. */
    @Test fun noQuestionUsesSomethingThatWasNotTaughtYet() {
        // Days, months and pairs of words are learned whole, by ear and by sight, because two letters written as one are not taught yet.
        val taught = HashSet<Char>()
        kannada.sets.forEach { s ->
            s.items.forEach { i -> when (i.kind) { KnKind.LETTER, KnKind.NUMBER -> taught += i.symbol.toSet(); KnKind.SIGN -> taught += i.sign.single(); else -> {} } }
            repeat(20) { seed -> kannada.lesson(s, emptyList(), Random(seed)).filter { it.options.isNotEmpty() && it.right != it.item.emoji && it.item.kind != KnKind.NAME }.forEach { p -> assertEquals("${p.item.id} ${p.options}", emptySet<Char>(), p.options.flatMap { it.toList() }.toSet() - taught) } }
        }
    }

    @Test fun longAndShortSignsAreAskedAgainstEachOther() {
        val fish = kannada.sets.first { it.id == "signs-2" }
        kannada.lesson(fish, emptyList(), Random(1)).filter { it.item.symbol == "ಮೀ" && it.options.isNotEmpty() }.forEach { assertTrue("ಮಿ" in it.options) }
    }

    @Test fun hardThingsComeBackAtOnceAndKnownOnesLater() {
        val first = kannada.next(emptyMap())!!; assertEquals("vowels-1", first.id)
        val (a, b, c, d) = first.items.map { it.id }
        var m = Kannada.after(emptyMap(), first.items.map { it.id }, listOf(a to true, a to true, b to true, b to false, c to true), 0L)
        assertEquals("vowels-2", kannada.next(m)!!.id)
        assertEquals("missed, or not shown yet", listOf(b, d), kannada.due(m, 0L).map { it.id })
        assertEquals("the same day counts once", m[a], Kannada.after(m, emptyList(), listOf(a to true), 1000L)[a])
        m = Kannada.after(m, emptyList(), listOf(a to true, b to true), day)
        assertTrue(m.getValue(a).known); assertFalse(m.getValue(b).known)
        assertFalse(a in kannada.due(m, 3 * day).map { it.id }); assertTrue(a in kannada.due(m, 4 * day).map { it.id })
        m = Kannada.after(m, emptyList(), listOf(a to false), 4 * day)
        assertFalse("forgotten again", m.getValue(a).known)
    }

    @Test fun aLessonMixesInEarlierThingsAndNeverAsksTheSameTwiceInARow() {
        val old = kannada.sets[0].items
        val l = kannada.lesson(kannada.sets[5], old, Random(3))
        assertEquals(Kannada.AGAIN, l.map { it.item }.distinct().count { it in old })
        l.filter { it.options.isNotEmpty() }.zipWithNext().forEach { (p, q) -> assertNotEquals(p.item.id, q.item.id) }
        assertNull(kannada.next(kannada.items.associate { it.id to KnMark() }))
    }

    /** Every form is checked against the letters and signs of the lessons and against Unicode's own names. */
    @Test fun aFamilyIsTheLetterWithEverySign() {
        assertEquals(kannada.items.filter { it.kind == KnKind.LETTER && it.symbol.length == 1 && it.symbol[0] >= 'ಕ' && it.symbol !in listOf("ಙ", "ಞ") }.map { it.symbol }, KannadaFamilies.letters)
        val ka = KannadaFamilies.of("ಕ"); assertEquals("ಕ ಕಾ ಕಿ ಕೀ ಕು ಕೂ ಕೃ ಕೆ ಕೇ ಕೈ ಕೊ ಕೋ ಕೌ ಕಂ ಕಃ".split(" "), ka.map { it.symbol }); assertEquals("ka", ka[0].roman); assertEquals("koo", ka[11].roman)
        val vowel = mapOf("aa" to "AA", "i" to "I", "ii" to "II", "u" to "U", "uu" to "UU", "ru" to "VOCALIC R", "e" to "E", "ee" to "EE", "ai" to "AI", "o" to "O", "oo" to "OO", "au" to "AU")
        for (l in KannadaFamilies.letters) {
            val f = KannadaFamilies.of(l); assertEquals(15, f.map { it.symbol }.distinct().size)
            f.drop(1).dropLast(2).forEach { m -> assertEquals("KANNADA VOWEL SIGN ${vowel[m.roman.removePrefix(f[0].roman.dropLast(1))]}", Character.getName(m.sign.single().code)) }
            repeat(5) { seed ->
                val q = KannadaFamilies.questions(l, Random(seed)); assertEquals(KannadaFamilies.ASKED, q.map { it.member }.distinct().size)
                q.forEach { assertEquals(3, it.options.distinct().size); assertTrue(it.member.symbol in it.options) }
            }
        }
        // The lessons write the same letters in the same way.
        kannada.items.filter { it.kind == KnKind.SIGN }.forEach { i -> assertTrue(i.symbol, KannadaFamilies.of(i.symbol.take(1)).any { it.symbol == i.symbol }) }
    }
}
