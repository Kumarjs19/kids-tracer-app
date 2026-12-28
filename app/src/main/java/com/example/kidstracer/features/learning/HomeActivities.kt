package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONObject

/** Something short to do together without the phone. [because] says which lessons it comes from, so a parent can judge it. */
data class HomeActivity(val skill: Skill, val title: String, val how: String, val because: String, val done: Boolean = false)

/**
 * At most three things to do at home, for the skills where this child needed the most help. Only counts from the lessons are
 * used, and nothing is said about why a child finds something hard.
 */
object HomeActivities {
    const val MAX = 3
    /** One slip of the finger is not a reason to practise. */
    const val ENOUGH = 2

    fun of(content: Content, records: Map<String, ItemRecord>, done: Set<Skill> = emptySet()): List<HomeActivity> {
        val names = content.journeys.flatMap { it.items }.associate { it.id to it.name }
        val homes = content.journeys.flatMap { it.items }.mapNotNull { i -> i.experiment?.let { i.id to it.home } }.toMap()
        fun help(r: SkillRecord) = r.attempts - r.correct + r.helped
        return Skill.values().mapNotNull { s ->
            val hard = records.values.filter { it.itemId in names }.mapNotNull { r -> r.skills[s]?.let { r to help(it) } }.filter { it.second > 0 }
            if (hard.sumOf { it.second } < ENOUGH) return@mapNotNull null
            val items = hard.sortedByDescending { it.second }.map { names.getValue(it.first.itemId) }.distinct().take(3)
            val (title, idea) = idea(s)
            // An experiment that was hard is worth doing for real.
            val how = if (s != Skill.EXPERIMENTS) idea else hard.sortedByDescending { it.second }.firstNotNullOfOrNull { homes[it.first.itemId] } ?: idea
            hard.sumOf { it.second } to HomeActivity(s, title, how, "Needed help with: ${items.joinToString(", ")}.", s in done)
        }.sortedByDescending { it.first }.map { it.second }.take(MAX)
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
        Skill.SORTING -> "Tidy and sort" to "Sort toys or kitchen things into groups. Ask your child to say why each thing belongs."
        Skill.LISTENING -> "Rhyme and clap" to "Say a word and find one that rhymes. Then clap the parts of your names."
        Skill.LITTLE_WORDS -> "Word spotting" to "Choose one little word. Count how often you find it on one page of a book."
        Skill.NEW_WORDS -> "Silly words" to "Write three-letter words that mean nothing, such as mub. Your child sounds them out."
        Skill.SHAPES -> "Shape walk" to "Find circles, triangles and rectangles at home. Then compare two things: which is longer, and which is heavier?"
        Skill.NO_PICTURES -> "True or silly?" to "Write two short sentences, such as: A dog can run. A bed can run. Your child reads both and finds the true one."
        Skill.EXPERIMENTS -> "Guess, try, look" to "Before you do something at home, ask: what will happen? Look together, then ask why."
    }
}

/** What a parent has ticked. A tick lasts a week, and then the activity may come back if it is still needed. */
class HomeBook(private val store: KeyValueStore, private val now: () -> Long = { System.currentTimeMillis() }) {
    fun done(learner: String): Set<Skill> = read(learner).filter { now() - it.value in 0 until WEEK_MS }.keys

    fun tick(learner: String, skill: Skill, done: Boolean) {
        val m = read(learner).toMutableMap()
        if (done) m[skill] = now() else m.remove(skill)
        store.putString(key(learner), JSONObject(m.mapKeys { it.key.name }).toString())
    }

    fun forget(learner: String) = store.remove(key(learner))

    private fun read(learner: String): Map<Skill, Long> = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return emptyMap())
        Skill.values().filter { o.has(it.name) }.associateWith { o.getLong(it.name) }
    }.getOrDefault(emptyMap())

    private fun key(learner: String) = "home_done_v1_$learner"

    companion object { const val WEEK_MS = 7 * MasteryTracker.DAY_MS }
}
