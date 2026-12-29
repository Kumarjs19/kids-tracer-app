package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt
import kotlin.random.Random

/** The parts of a growth check, in order. [perMinute] is only read, never counted out of a total. */
enum class GrowthPart(val label: String, val tell: String) {
    LETTERS("Letter sounds", "Point to the letter. Ask: “Which sound does it make?”"),
    WORDS("Reading words", "Ask: “Can you read this word?”"),
    MADE_UP("Reading made-up words", "Say: “This is not a real word. Can you read it?” It shows whether your child can sound out something new."),
    READING("Reading aloud", "Your child reads for up to one minute."),
    NUMBERS("Numbers", "Read the question aloud."),
}

/** One set of things to ask. The four sets are made the same way, so that a child does not meet the same words twice. */
data class GrowthForm(val name: String, val letters: List<Char>, val words: List<String>, val madeUp: List<String>, val story: List<String>, val numbers: List<String>, val dots: Int) {
    val storyWords: List<String> get() = story.flatMap { it.split(' ') }
    /** What is asked in a part that goes card by card. */
    fun cards(p: GrowthPart): List<String> = when (p) {
        GrowthPart.LETTERS -> letters.map { it.toString() }
        GrowthPart.WORDS -> words
        GrowthPart.MADE_UP -> madeUp
        GrowthPart.READING -> emptyList()
        GrowthPart.NUMBERS -> listOf("How many dots?") + numbers
    }
}

/** What one check showed. [perMinute] is the number of words read right in a minute. [lessons] counts the lessons done until then. */
data class Growth(val form: Int, val atMs: Long, val letters: Int, val words: Int, val madeUp: Int, val perMinute: Int, val numbers: Int, val lessons: Int) {
    fun of(p: GrowthPart): Int = when (p) { GrowthPart.LETTERS -> letters; GrowthPart.WORDS -> words; GrowthPart.MADE_UP -> madeUp; GrowthPart.READING -> perMinute; GrowthPart.NUMBERS -> numbers }
}

/**
 * The same short check before and after some weeks of learning, led by a grown-up who listens to the child. The app does not judge the voice.
 * It shows whether a child reads and counts better than before. It does not show that the app is the reason.
 */
object GrowthCheck {
    const val AGAIN_MS = 28L * MasteryTracker.DAY_MS
    const val MINUTE_MS = 60_000L

    private fun set(name: String, seed: Int, words: String, madeUp: String, story: String, dots: Int, vararg numbers: String) =
        GrowthForm(name, ('a'..'z').shuffled(Random(seed)), words.split(' '), madeUp.split(' '), story.split('|'), numbers.toList(), dots)

    val forms = listOf(
        set("A", 11, "map hen lip fox cup ship frog rain sunset rabbit", "zat vep mib zom vub",
            "Ben has a red hen.|The hen sits in a box.|The box is on a mat.|A fox runs up the hill.|Ben can see the fox.|He gets the hen and runs in.|The hen is not sad.",
            8, "Which is more, 7 or 9?", "Which number comes after 19?", "Which number comes before 12?", "3 + 4", "9 − 5", "8 + 6", "How many tens are in 34?"),
        set("B", 12, "pan jet zip log bud shop flag boat picnic kitten", "vaf lem fip pov zun",
            "Sam has a big dog.|The dog is in the mud.|The mud is on the rug.|Mum runs to get a mop.|Sam can fill the tub.|He gets the dog and hops in.|The dog is not bad.",
            9, "Which is more, 8 or 6?", "Which number comes after 29?", "Which number comes before 15?", "2 + 6", "8 − 3", "7 + 5", "How many tens are in 52?"),
        set("C", 13, "van web rib pot jug chin drum feet cobweb button", "vab kem tiv mof jup",
            "Jan has a tan cat.|The cat naps on the bed.|The bed is in the sun.|A bug hops up the rug.|Jan can see the bug.|She gets a cup and a lid.|The bug is in luck.",
            7, "Which is more, 5 or 8?", "Which number comes after 39?", "Which number comes before 14?", "4 + 5", "10 − 6", "9 + 4", "How many tens are in 47?"),
        set("D", 14, "jam leg wig cot tub fish swim seed insect basket", "nal nef yim lom bup",
            "Tom has a wet hat.|The hat is on a peg.|The peg is by the bin.|A pup runs to the peg.|Tom can see the pup.|He gets the hat and sits up.|The pup is not sad.",
            6, "Which is more, 9 or 6?", "Which number comes after 49?", "Which number comes before 17?", "5 + 3", "9 − 4", "6 + 7", "How many tens are in 63?"),
    )

    /** Where each letter is heard, for the grown-up. */
    private val heardIn = "apple ball cat dog egg fish goat hat ink jam kite leg man net on pen queen rat sun top up van wet fox yes zip".split(' ')
    fun hint(letter: Char): String = heardIn[letter - 'a'].let { if (letter == 'x') "The sound at the end of “$it”." else "The sound at the start of “$it”." }

    fun total(p: GrowthPart): Int = forms[0].cards(p).size

    /** Words read right in one minute. [reached] words were read in [ms], and [missed] of them not yet. */
    fun perMinute(reached: Int, missed: Int, ms: Long): Int =
        if (reached <= 0) 0 else ((reached - missed).coerceAtLeast(0) * MINUTE_MS / ms.coerceIn(5_000L, MINUTE_MS).toDouble()).roundToInt()

    /** "Letter sounds: 9 → 17 of 26". Oldest first. */
    fun line(p: GrowthPart, all: List<Growth>): String =
        "${p.label}: " + all.takeLast(4).joinToString(" → ") { it.of(p).toString() } + if (p == GrowthPart.READING) " words a minute" else " of ${total(p)}"

    /** A table for studying a group of children: a code for each child, never a name, a school or a date. */
    fun table(children: List<Triple<String, String, List<Growth>>>): String = buildString {
        appendLine("child,grade,check,set,days_since_first,lessons_so_far,letter_sounds_of_26,words_of_10,made_up_words_of_5,words_per_minute,numbers_of_8")
        for ((code, grade, all) in children) all.forEachIndexed { i, g ->
            appendLine(listOf(code, grade.replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim(), i + 1, forms[g.form].name, (g.atMs - all[0].atMs) / MasteryTracker.DAY_MS, g.lessons, g.letters, g.words, g.madeUp, g.perMinute, g.numbers).joinToString(","))
        }
    }.trimEnd()
}

/** Keeps the growth checks of each child on this phone. */
class GrowthBook(private val store: KeyValueStore, private val now: () -> Long = { System.currentTimeMillis() }) {
    /** Oldest first. The first one always stays, since everything is compared with it. */
    fun all(learner: String): List<Growth> = read(learner)?.optJSONArray("checks")?.let { a ->
        (0 until a.length()).mapNotNull { i -> runCatching { a.getJSONArray(i).let { g -> Growth(g.getInt(0).coerceIn(GrowthCheck.forms.indices), g.getLong(1), g.getInt(2), g.getInt(3), g.getInt(4), g.getInt(5), g.getInt(6), g.getInt(7)) } }.getOrNull() }
    }.orEmpty()

    /** The set for the next check, so that the same words come back only after all the others. */
    fun next(learner: String): Int = all(learner).lastOrNull()?.let { (it.form + 1) % GrowthCheck.forms.size } ?: 0

    fun due(learner: String): Boolean = all(learner).lastOrNull()?.let { now() - it.atMs >= GrowthCheck.AGAIN_MS } ?: true

    /** [right] has the result of every part, in the order of [GrowthPart]. */
    fun add(learner: String, form: Int, right: List<Int>, lessons: Int): Growth {
        val g = Growth(form, now(), right[0], right[1], right[2], right[3], right[4], lessons)
        val l = all(learner) + g
        val kept = if (l.size > KEPT) l.take(1) + l.takeLast(KEPT - 1) else l
        store.putString(key(learner), JSONObject().put("code", code(learner)).put("checks", JSONArray(kept.map { JSONArray(listOf(it.form, it.atMs, it.letters, it.words, it.madeUp, it.perMinute, it.numbers, it.lessons)) })).toString())
        return g
    }

    /** Stands for the child in a shared table. It is made up by chance, and only this phone knows whose it is. */
    fun code(learner: String): String = read(learner)?.optString("code").orEmpty().ifEmpty { (1..5).map { LETTERS.random() }.joinToString("") }

    fun forget(learner: String) = store.remove(key(learner))

    private fun read(learner: String) = runCatching { JSONObject(store.getString(key(learner)) ?: return null) }.getOrNull()
    private fun key(learner: String) = "growth_v1_$learner"

    companion object { const val KEPT = 12; private const val LETTERS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789" }
}
