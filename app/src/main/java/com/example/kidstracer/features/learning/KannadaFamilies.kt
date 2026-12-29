package com.example.kidstracer.features.learning

import kotlin.random.Random

/** One letter of a family: the family's own letter with [sign] on it. [roman] writes long vowels double. */
data class FamilyMember(val symbol: String, val sign: String, val roman: String)

/** Which letter do the family's letter and [member]'s sign make? */
data class FamilyQuestion(val member: FamilyMember, val options: List<String>)

/** Gunithakshara: every consonant with each vowel sign on it. The letters follow from the rules of the script, so none is typed by hand. */
object KannadaFamilies {
    private const val LETTERS = "ಕಖಗಘಚಛಜಝಟಠಡಢಣತಥದಧನಪಫಬಭಮಯರಲವಶಷಸಹಳ"
    private val ROMAN = "k kh g gh ch chh j jh t th d dh n t th d dh n p ph b bh m y r l v sh sh s h l".split(" ")
    private val SIGNS = listOf("" to "a", "ಾ" to "aa", "ಿ" to "i", "ೀ" to "ii", "ು" to "u", "ೂ" to "uu", "ೃ" to "ru", "ೆ" to "e", "ೇ" to "ee", "ೈ" to "ai", "ೊ" to "o", "ೋ" to "oo", "ೌ" to "au", "ಂ" to "am", "ಃ" to "aha")
    /** What a child mixes up: the short and the long one, and signs that look alike. */
    private val NEAR = listOf("ಾೌ", "ಿೀ", "ುೂೃ", "ೆೇೈ", "ೊೋೌ", "ಂಃ").map { g -> g.map { it.toString() } }
    const val ASKED = 6

    val letters: List<String> = LETTERS.map { it.toString() }

    /** The id under which a finished family is kept, next to the other Kannada lessons. */
    fun id(letter: String) = "kn:family:$letter"

    fun of(letter: String): List<FamilyMember> = ROMAN[letters.indexOf(letter)].let { r -> SIGNS.map { (s, v) -> FamilyMember(letter + s, s, r + v) } }

    fun questions(letter: String, random: Random): List<FamilyQuestion> {
        val all = of(letter).filter { it.sign.isNotEmpty() }
        return all.shuffled(random).take(ASKED).map { m ->
            val near = NEAR.filter { m.sign in it }.flatten().distinct().filter { it != m.sign }.shuffled(random)
            val wrong = (near + all.map { it.sign }.shuffled(random)).distinct().filter { it != m.sign }.take(2)
            FamilyQuestion(m, (wrong + m.sign).map { letter + it }.shuffled(random))
        }
    }
}
