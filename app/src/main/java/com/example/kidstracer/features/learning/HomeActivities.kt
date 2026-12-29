package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONObject

/** Something short to do together without the phone. [because] says which lessons it comes from, so a parent can judge it. */
data class HomeActivity(val skill: Skill, val title: String, val how: String, val because: String, val done: Boolean = false,
    /** How it went alone since the activity was ticked. Empty when it was not, or nothing was asked since. */
    val since: String = "",
)

/**
 * At most three things to do at home, for the skills where this child needed the most help. Only counts from the lessons are
 * used, and nothing is said about why a child finds something hard.
 */
object HomeActivities {
    const val MAX = 3
    /** One slip of the finger is not a reason to practise. */
    const val ENOUGH = 2
    /** Questions after a tick before it can be called going well. */
    const val WELL = 4

    fun of(content: Content, records: Map<String, ItemRecord>, done: Set<Skill> = emptySet(), ticks: Map<Skill, HomeBook.Tick> = emptyMap()): List<HomeActivity> {
        val names = content.journeys.flatMap { it.items }.associate { it.id to it.name }
        val homes = content.journeys.flatMap { it.items }.mapNotNull { i -> i.experiment?.let { i.id to it.home } }.toMap()
        fun help(r: SkillRecord) = r.attempts - r.correct + r.helped
        return Skill.values().mapNotNull { s ->
            val hard = records.values.filter { it.itemId in names }.mapNotNull { r -> r.skills[s]?.let { r to help(it) } }.filter { it.second > 0 }
            if (hard.sumOf { it.second } < ENOUGH) return@mapNotNull null
            val before = ticks[s]; val now = HomeBook.Tick.of(records, s)
            val asked = now.attempts - (before?.attempts ?: now.attempts); val alone = now.alone - (before?.alone ?: now.alone)
            // Going well alone since then, so something else deserves the time.
            if (asked >= WELL && alone * 5 >= asked * 4) return@mapNotNull null
            val items = hard.sortedByDescending { it.second }.map { names.getValue(it.first.itemId) }.distinct().take(3)
            val slip = Slip.values().filter { s in seenIn(it) }.map { p -> p to hard.sumOf { it.first.mistakes[p.name] ?: 0 } }.filter { it.second >= Slip.ENOUGH }.maxByOrNull { it.second }
            val (title, idea) = slip?.let { idea(it.first, items.first()) } ?: idea(s)
            // An experiment that was hard is worth doing for real.
            val how = if (s != Skill.EXPERIMENTS) idea else hard.sortedByDescending { it.second }.firstNotNullOfOrNull { homes[it.first.itemId] } ?: idea
            hard.sumOf { it.second } to HomeActivity(s, title, how, "Needed help with: ${items.joinToString(", ")}." + (slip?.let { " ${it.first.label} (${it.second} times)." } ?: ""), s in done,
                if (asked > 0) "Since you did this: $alone of $asked right alone." else "")
        }.sortedByDescending { it.first }.map { it.second }.take(MAX)
    }

    /** Where a pattern of mistakes says something about a skill. */
    private fun seenIn(p: Slip): Set<Skill> = when (p) {
        Slip.LOOK_ALIKE -> setOf(Skill.LETTERS, Skill.SOUNDS, Skill.NUMBERS)
        Slip.FIRST_LETTER -> setOf(Skill.READING, Skill.NEW_WORDS, Skill.BLENDING)
        Slip.PART_SENTENCE -> setOf(Skill.SENTENCES)
        Slip.LOST_NOT, Slip.WORD_ORDER, Slip.ONE_WORD -> setOf(Skill.NO_PICTURES, Skill.SENTENCES)
        Slip.ONE_OFF -> setOf(Skill.NUMBERS, Skill.MATHS_PICTURES, Skill.CALCULATING, Skill.NUMBER_LINE)
        Slip.OTHER_SIGN, Slip.COPIED -> setOf(Skill.MATHS_PICTURES, Skill.MATHS_STORIES, Skill.CALCULATING)
    }

    private fun idea(p: Slip, item: String): Pair<String, String> = when (p) {
        Slip.LOOK_ALIKE -> "Same or different?" to "Write $item with a finger in flour or sand, next to one that looks like it. Trace both and say what is different."
        Slip.FIRST_LETTER -> "Slide and read" to "Write a short word and cover it. Uncover one letter at a time, right to the end. Only then say the word."
        Slip.PART_SENTENCE -> "A finger under every word" to "Write a short sentence. Your child points at each word up to the full stop, and then tells you what it says."
        Slip.LOST_NOT -> "The not game" to "Say: Touch your nose. Do not touch your nose. Then write: The cup is hot. The cup is not hot. Ask what changed."
        Slip.WORD_ORDER -> "Swap two words" to "Write the words of \"The cat is on the bed\" on bits of paper. Read it, swap cat and bed, and read it again. Draw both."
        Slip.ONE_WORD -> "Find the change" to "Write two sentences with one word changed: The ant is a bug. The ant is a bus. Your child finds the word and reads both."
        Slip.ONE_OFF -> "Move and count" to "Put some small things in a row. Your child moves each one while counting it. The last number is how many there are."
        Slip.OTHER_SIGN -> "More or fewer?" to "Tell a story with real snacks: some come, or some are eaten. Ask first if there will be more or fewer. Then count."
        Slip.COPIED -> "What do we want to know?" to "Tell a short number story. Before counting, your child says in their own words what we want to find out."
    }

    private fun idea(s: Skill): Pair<String, String> = when (s) {
        Skill.LETTERS -> "Letter hunt" to "Look for these letters on packets and signs. Say a word that starts with each one."
        Skill.NUMBERS -> "Count out loud" to "Count real things, such as spoons or steps. Touch each one, and say the last number again."
        Skill.COMPARING -> "Who has more?" to "Make two heaps of small things. Guess which has more, then count both."
        Skill.TENS -> "Bundles of ten" to "Tie ten sticks or straws together. Show a number with one bundle and some single ones."
        Skill.NUMBER_LINE -> "Jump the numbers" to "Write 0 to 10 in a line on the floor. Stand on a number, then jump forward or back."
        Skill.PATTERNS -> "Pairs of socks" to "Put socks in pairs and count them in twos. Is one left over? Then the number is odd."
        Skill.MATHS_PICTURES -> "Sums with spoons" to "Put out 3 spoons and add 2 more. How many now? Then take some away."
        Skill.MATHS_STORIES -> "Snack stories" to "Tell a short story: you had 5 grapes and ate 2. Let your child act it out before answering."
        Skill.CALCULATING -> "Dice sums" to "Throw two dice. Add the dots, then take the small number from the big one."
        Skill.SOUNDS -> "I spy a sound" to "Say: I spy something that starts like \"mmm\". Say the sound, not the name of the letter."
        Skill.BLENDING -> "Robot talk" to "Say a word in pieces, like a robot: c, a, t. Your child puts it together."
        Skill.BUILDING -> "Paper letters" to "Write letters on bits of paper. Make a word, then swap one letter to make another."
        Skill.READING -> "Word cards" to "Write these words on cards. Turn one over, sound it out together, then find the thing or draw it."
        Skill.SENTENCES -> "Act the sentence" to "Write a short sentence, such as: The cap is on the bed. Your child reads it and does it."
        Skill.STORIES -> "Tell it back" to "Read a story together. Ask who was in it, and what happened first and last."
        Skill.WORDS -> "Word of the day" to "Pick one new word in the morning. Each of you uses it in a sentence before bedtime."
        Skill.GRAMMAR -> "Hide the teddy" to "Hide a toy and give clues: it is under something, next to something. Then swap: your child hides it and tells you."
        Skill.CALENDAR -> "Our calendar" to "Every morning find today on a calendar. Say what day it is, what yesterday was, and what comes tomorrow."
        Skill.TALES -> "Story at bedtime" to "Tell a short story without a book. Then ask who was in it, what went wrong, and how it ended."
        Skill.FRACTIONS -> "Fair shares" to "Cut a roti or an apple into two equal parts, then into four. Ask which part is bigger, a half or a quarter."
        Skill.SORTING -> "Tidy and sort" to "Sort toys or kitchen things into groups. Ask your child to say why each thing belongs."
        Skill.LISTENING -> "Rhyme and clap" to "Say a word and find one that rhymes. Then clap the parts of your names."
        Skill.LITTLE_WORDS -> "Word spotting" to "Choose one little word. Count how often you find it on one page of a book."
        Skill.NEW_WORDS -> "Silly words" to "Write three-letter words that mean nothing, such as mub. Your child sounds them out."
        Skill.SHAPES -> "Shape walk" to "Find circles, triangles and rectangles at home. Then compare two things: which is longer, and which is heavier?"
        Skill.NO_PICTURES -> "True or silly?" to "Write two short sentences, such as: A dog can run. A bed can run. Your child reads both and finds the true one."
        Skill.TEAMS -> "Letter team hunt" to "Look for sh, ch, ee or oo in a book or on packets. Read the word together and say the sound that the two letters make."
        Skill.TIME_MONEY -> "Shop and clock" to "Play shop with real coins: pay 7 rupees, then 12. During the day ask: where is the short hand now?"
        Skill.ALGEBRA -> "What is in my hand?" to "Show 7 beans. Hide some in one hand and leave the rest on the table. How many are in the hand? Then swap."
        Skill.EXPERIMENTS -> "Guess, try, look" to "Before you do something at home, ask: what will happen? Look together, then ask why."
    }
}

/** What a parent has ticked. A tick lasts a week, and then the activity comes back unless the child does it alone by then. */
class HomeBook(private val store: KeyValueStore, private val now: () -> Long = { System.currentTimeMillis() }) {
    /** How many questions about one skill there were, and how many were right without help. Kept to see whether an activity made a difference. */
    data class Tick(val atMs: Long, val attempts: Int, val alone: Int) {
        companion object {
            fun of(records: Map<String, ItemRecord>, s: Skill, atMs: Long = 0L): Tick {
                val l = records.values.mapNotNull { it.skills[s] }
                return Tick(atMs, l.sumOf { it.attempts }, l.sumOf { it.correct - it.helped })
            }
        }
    }

    fun done(learner: String): Set<Skill> = ticks(learner).filter { now() - it.value.atMs in 0 until WEEK_MS }.keys

    fun tick(learner: String, skill: Skill, done: Boolean) {
        val m = ticks(learner).toMutableMap()
        if (done) m[skill] = Tick.of(MasteryTracker(store, now).all(learner), skill, now()) else m.remove(skill)
        val o = JSONObject()
        m.forEach { (s, t) -> o.put(s.name, JSONObject().put("t", t.atMs).put("n", t.attempts).put("ok", t.alone)) }
        store.putString(key(learner), o.toString())
    }

    fun forget(learner: String) {
        store.remove(key(learner))
        store.remove("home_done_v1_$learner") // from an earlier version
    }

    fun ticks(learner: String): Map<Skill, Tick> = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return emptyMap())
        Skill.values().filter { o.has(it.name) }.mapNotNull { s -> o.optJSONObject(s.name)?.let { s to Tick(it.getLong("t"), it.getInt("n"), it.getInt("ok")) } }.toMap()
    }.getOrDefault(emptyMap())

    private fun key(learner: String) = "home_done_v2_$learner"

    companion object { const val WEEK_MS = 7 * MasteryTracker.DAY_MS }
}
