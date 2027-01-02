package com.example.kidstracer.features.learning

import org.json.JSONArray
import org.json.JSONObject

/** How well a child knows one thing. Never speed: only understanding, independence and recall after a gap. */
enum class Mastery(val label: String, val blurb: String) {
    INTRODUCED("Introduced", "Has seen it"),
    PRACTISING("Practising", "Keep practising"),
    DEVELOPING("Developing", "Right with a little help"),
    MASTERED("Mastered", "Right on their own"),
    RETAINED("Retained", "Remembered after a break"),
}

/** The kinds of step a lesson is made of. Each journey chooses which ones it uses. */
enum class StepKind(val label: String) {
    MEET("Meet it"),
    COUNT("Count it"),
    TRACE("Trace it"),
    FIND("Find it"),
    RECALL("Remember it"),
    /** Hear a letter sound and pick the letter. */
    SOUND("Listen"),
    /** Hear separate sounds and pick the picture they make together. */
    BLEND("Blend it"),
    /** Make the word from letter tiles. */
    BUILD("Build it"),
    /** Hear a whole word and pick it out in writing. */
    HEAR("Hear it"),
    /** See a word and pick its picture. */
    READ("Read it"),
    /** Read a sentence alone and pick the picture of it. */
    SENTENCE("Read it"),
    /** Read a story line by line, without pictures. Nothing is scored here: the questions after it show what was understood. */
    STORY("Read it"),
    /** Answer a question about the sentence or story. */
    ANSWER("Think"),
    /** Pick the biggest or smallest of three numbers. */
    COMPARE("Compare"),
    /** Make the number with ten beads and one beads. */
    ABACUS("Tens and ones"),
    /** Adding, taking away or parts of a number, shown with dots before any signs. */
    SHOW("See it"),
    /** A little story with numbers in it. */
    PROBLEM("Story"),
    /** The same idea with numbers and signs only. */
    SUM("Work it out"),
    /** One number of the sum is hidden. */
    MISSING("Find the missing one"),
    /** Pick the one picture that belongs to a group. */
    SORT("Sort it"),
    /** Two belong together, one does not. */
    ODD_ONE("Odd one out"),
    /** See one thing and say which group it belongs to. */
    PLACE("Where does it go?"),
    /** Swap one letter to make the next word: cat, hat, bat. */
    CHANGE("Change it"),
    /** Pick the little word that is missing from a sentence. */
    GAP("Fill the gap"),
    /** Read words that no lesson has ever shown or said. */
    DECODE("Sound it out"),
    /** Hear a word and find the letter at its start, middle or end. */
    SPLIT("Listen inside"),
    /** Pick the true one of three written sentences. No pictures. */
    TRUTH("Read and think"),
    /** Guess what an experiment will do. Never marked. */
    PREDICT("Guess"),
    WATCH("Watch"),
    /** Say why it happened. */
    EXPLAIN("Say why"),
    /** Use the same idea somewhere new. */
    APPLY("Use it"),
    /** Lay blocks along a line until they are just as long. */
    LAY("Measure it"),
    DIFFER("How much longer"),
    /** Tap things from first to last. */
    ORDER("In order"),
    /** Find every shape of one kind, whichever way it is turned. */
    TURNED("Find them all"),
    /** Hear a word and find the two letters that are missing. */
    TEAM("Letter team"),
    /** Read words with two letters that make one sound. */
    TEAM_READ("Read it alone"),
    CLOCK("Read the clock"),
    SET_CLOCK("Set the clock"),
    PAY("Pay with coins"),
    LATER("What time is it later?"),
    GEOMETRY("Look closely"),
    /** Find the number that a shape stands for. */
    ALGEBRA("Shape puzzle"),
    /** Numbers up to 100, seen as bundles of ten and single ones. */
    TENS_ONES("Tens and ones"),
    /** Equal groups, which is where times and sharing begin. */
    GROUPS("Same groups"),
    /** Facts and words, a few questions from a bigger collection. */
    QUIZ("Think and choose"),
    CALENDAR("Days and months"),
    /** Say where something is: in, on, under. */
    WHERE("Where is it?"),
    /** The signs for more, less and the same. */
    SIGNS("Which sign?"),
    /** Halves and quarters. */
    PARTS("Equal parts"),
    /** Things that always come in the same order: the planets, or how a plant grows. */
    STAGES("In the right order"),
}

/** Who has checked a piece of content. Only a named person can move it past DRAFT. */
enum class ContentReview { DRAFT, REVIEWED, APPROVED, PUBLISHED }

/** How a sound is made, which decides what a good recording of it is like. */
enum class PhonemeKind { /** A quick burst: b, t, k. */ STOP, /** Can be held: m, s, f. */ HOLD, VOWEL, /** Short and moving: w, y, h, and pairs such as x. */ GLIDE }

/**
 * One speech sound. [ipa] says which sound it is; [guide] tells an adult how to record it. Neither is ever given to the
 * phone's voice, which can only read spellings and would turn b into "buh".
 */
data class Phoneme(val id: String, val ipa: String, val kind: PhonemeKind, val example: String, val guide: String,
    val review: ContentReview = ContentReview.DRAFT, val reviewedBy: String = "",
) {
    /** What to say when recording it: "only the start of ball". Naming just the word led adults to record the whole word. */
    val part: String get() = if (example.endsWith(AT_END)) "only the end of ${example.removeSuffix(AT_END)}" else "only the start of ${example.replace(", ", " or ")}"

    /** For quick sounds: b, d and g use the voice, and p, t and k are only air. */
    val voiced: Boolean get() = id !in setOf("p", "t", "k")

    /** What to say, as an adult would write it down: "sssss". Never given to the phone's voice. */
    val say: String get() = when (kind) { PhonemeKind.HOLD -> id.repeat(5); PhonemeKind.VOWEL -> id.repeat(3); else -> id }
    val how: String get() = when (kind) {
        PhonemeKind.HOLD -> "Hold it for about a second."
        PhonemeKind.VOWEL -> "Hold it for half a second. Keep your mouth still."
        PhonemeKind.STOP -> if (voiced) "One quick sound. The app cuts off anything after it." else if (id == "p") "Blow out a candle: one short puff, no voice." else "Whisper it: one quick puff, no voice."
        PhonemeKind.GLIDE -> "Very short, then stop."
    }

    /** The word a careless recording would hold instead: "ball". */
    val word: String get() = example.removeSuffix(AT_END).substringBefore(",")

    private companion object { const val AT_END = " (at the end)" }
}

/** Something to play aloud: words by the phone's voice, or a real recording of one sound. */
sealed class Say {
    data class Words(val text: String) : Say()
    data class Sound(val phoneme: String) : Say()
}

/** A sentence that says where something is: "The cat is on the bed." Both words come from lessons the child has already had. */
data class Sentence(val who: String, val whoEmoji: String, val link: String, val where: String, val whereEmoji: String)

/** A sentence with one little word left out, written as [HOLE]. With any of [wrong] in its place it would not be a sentence. */
data class Gap(val text: String, val wrong: List<String>) {
    fun with(word: String) = text.replace(HOLE, if (text.startsWith(HOLE)) word.replaceFirstChar { it.uppercase() } else word)
    companion object { const val HOLE = "___" }
}

/** A question about a story. [line] is where the answer can be found; both kinds of wrong answer are words the child can read. */
data class StoryQuestion(val ask: String, val answer: String, val wrong: List<String>, val line: Int)

/** A few lines made only of taught words. [first] is asked with the story in view, [later] with it hidden. */
data class Story(val lines: List<String>, val first: StoryQuestion, val later: StoryQuestion)

enum class SumKind { ADD, TAKE_AWAY, /** Two parts that make one number. */ PARTS }

/** One sum. ADD: [a] and [b] make [answer]. TAKE_AWAY: [a] take away [b]. PARTS: [b] and [answer] make [a]. */
data class Fact(val kind: SumKind, val a: Int, val b: Int) {
    val answer: Int get() = if (kind == SumKind.ADD) a + b else a - b
}

/** A word problem from the content file. {a} and {b} are the two numbers of the sum, in that order. */
data class WordProblem(val kind: SumKind, val emoji: String, val text: String) {
    fun fill(f: Fact) = text.replace("{a}", "${f.a}").replace("{b}", "${f.b}")
}

/**
 * Which sums a lesson may ask: the largest number in the sum is [low] to [high]. Every sum is listed by [facts] and the
 * lesson picks from that list, so a question that is out of range or below one cannot come up.
 */
data class SumRule(/** More than one: the child has to decide which it is. */ val kinds: List<SumKind>, val low: Int, val high: Int, val problems: List<WordProblem> = emptyList()) {
    /** 1: up to 5. 2: up to 10. 3: past ten. */
    val level: Int get() = if (high <= 5) 1 else if (high <= 10) 2 else 3

    fun facts(): List<Fact> = kinds.flatMap(::facts)

    fun facts(kind: SumKind): List<Fact> = (low..high).flatMap { whole ->
        (1 until whole).filter { it <= 10 && whole - it <= 10 }.map { if (kind == SumKind.ADD) Fact(kind, it, whole - it) else Fact(kind, whole, it) }
    }
}

/** Dots in boxes, ten boxes to a frame and five to a row, so a child sees fives and tens instead of counting every time. */
data class Dots(val blue: Int, val orange: Int = 0, /** How many of the last blue dots are crossed out. */ val crossed: Int = 0, /** 0 = as many full ten frames as needed. */ val boxes: Int = 0) {
    enum class Cell { BLUE, ORANGE, CROSSED, EMPTY }

    val cells: List<Cell> get() {
        val size = if (boxes > 0) boxes else (blue + orange + 9) / 10 * 10
        return List(size) { i -> if (i < blue - crossed) Cell.BLUE else if (i < blue) Cell.CROSSED else if (i < blue + orange) Cell.ORANGE else Cell.EMPTY }
    }

    /** For a screen reader: what is there, never the answer. */
    val spoken: String get() = buildList {
        if (blue > 10 && crossed == 0 && orange == 0) add("ten dots, then ${blue - 10} dots") else add(if (blue == 1) "1 blue dot" else "$blue blue dots")
        if (orange > 0) add(if (orange == 1) "1 orange dot" else "$orange orange dots")
        if (crossed > 0) add("$crossed of them crossed out")
        if (boxes > 0) add("in $boxes boxes")
    }.joinToString(", ")
}

/** One thing to learn: a letter, a number, a word, a sentence or a story. All wording comes from the content file, not from code. */
data class LearningItem(
    val id: String,
    /** What is shown and traced, e.g. "B" or "8". */
    val symbol: String,
    /** The word that goes with it ("Ball"), empty for numbers. */
    val cue: String,
    val emoji: String,
    /** Group used to pick look-alike wrong answers (e.g. "b d p q"). */
    val confusableWith: List<String>,
    /** How many objects to show and count (numbers only, else 0). */
    val quantity: Int,
    /** The [Phoneme] this letter teaches, e.g. "k" for the letter c. Empty when the item is not about sounds. */
    val sound: String = "",
    /** For a word: the [Phoneme] of each letter in order, e.g. k, a, t. */
    val blend: List<String> = emptyList(),
    /** True when the sound is at the end of [cue]. Only x: no simple word starts with its usual sound. */
    val soundAtEnd: Boolean = false,
    /** Set when [symbol] is a sentence to read. */
    val sentence: Sentence? = null,
    /** Set when the item is a story; [symbol] is then its title. */
    val story: Story? = null,
    /** Set when the item is a group of sums, such as "Adding up to 5"; [symbol] is then its title. */
    val sums: SumRule? = null,
    /** Set when the item is an idea such as odd and even; [symbol] is then its title. */
    val idea: NumberIdea? = null,
    /** Set when the item is about sorting things into groups; [symbol] is then its title. */
    val sorting: Sorting? = null,
    /** Set for a little word such as "the", which is learned as a whole. */
    val gap: Gap? = null,
    /** Set when the item is a chain of words that differ in one letter each time; [symbol] is then its title. */
    val chain: List<LearningItem> = emptyList(),
    /** Set when the item is a few words the child has never been told, made only of taught letters. */
    val fresh: List<LearningItem> = emptyList(),
    /** Set when the item is something to try out; [symbol] is then its question. */
    val experiment: Experiment? = null,
    /** Set when the item is about telling true sentences from silly ones. */
    val truths: List<Truth> = emptyList(),
    /** Set when the item is something to do with the hands, such as measuring. */
    val hands: HandsOn? = null,
    /** Set when the item is about letters that work together, such as sh. */
    val teams: List<LetterTeam> = emptyList(),
    /** The word cut where its sounds change, when that is not after every letter: sh, i, p. */
    val parts: List<String> = emptyList(),
    /** Set when the item is a collection of facts or words. */
    val quiz: Quiz? = null,
) {
    /** One box for each sound. */
    val boxes: List<String> get() = parts.ifEmpty { symbol.map { it.toString() } }

    /** Every word the child has to read here, in lower case. */
    val words: List<String> get() = (story?.let { it.lines + symbol } ?: listOf(symbol))
        .flatMap { l -> l.lowercase().filter { it.isLetter() || it == ' ' }.split(" ") }.distinct()

    /** True for whole text, which needs no tracing. */
    val isText: Boolean get() = sentence != null || story != null

    /** Takes a whole line in a list. */
    val isWide: Boolean get() = isText || sums != null || idea != null || sorting != null || chain.isNotEmpty() || fresh.isNotEmpty() || experiment != null || truths.isNotEmpty() || hands != null || teams.isNotEmpty() || quiz != null

    /** Short enough for a button, and without giving a sentence away. */
    val name: String get() = sentence?.let { "${it.who} + ${it.where}" } ?: symbol

    val startsOrEnds: String get() = if (soundAtEnd) "ends" else "starts"

    /** "b is for Ball", "x is at the end of Fox". */
    fun link(letter: String = symbol): String = if (soundAtEnd) "$letter is at the end of $cue" else "$letter is for $cue"
}

data class Journey(
    val id: String,
    val title: String,
    val emoji: String,
    val blurb: String,
    val steps: List<StepKind>,
    val items: List<LearningItem>,
    /** What to type into the worksheet/tracing engine for one item. */
    val traceInputPrefix: String,
    val review: ContentReview = ContentReview.DRAFT,
    val reviewedBy: String = "",
    /** Words such as "the" that a sentence needs and that are told, not sounded out. */
    val littleWords: List<String> = emptyList(),
)

data class Content(val schemaVersion: String, val reviewStatus: String, val journeys: List<Journey>, val phonemes: List<Phoneme> = emptyList(), val paths: List<LearningPath> = emptyList(),
    /** Words no lesson has, made of taught sounds, to see whether a child can read and not only remember. */
    val newWords: List<LearningItem> = emptyList(),
    /** Who and where fit together in any new sentence. "The sun is in the bed" can be read, but makes no sense. */
    val newWho: List<String> = emptyList(), val newWhere: List<String> = emptyList(),
) {
    fun journey(id: String): Journey? = journeys.firstOrNull { it.id == id }

    /** The picture of every word a lesson teaches. */
    val pictures: Map<String, String> get() = journeys.flatMap { it.items }.filter { it.blend.isNotEmpty() }.associate { it.symbol to it.emoji }

    /** The sounds of every word a lesson teaches, to sound it out wherever it is met. */
    val sounds: Map<String, List<String>> get() = journeys.flatMap { it.items }.filter { it.blend.isNotEmpty() }.associate { it.symbol to it.blend }

    /** Titles of everything no teacher has approved yet, for the parent dashboard. */
    fun waitingForReview(): List<String> =
        journeys.filter { it.review < ContentReview.APPROVED }.map { it.title } +
            phonemes.count { it.review < ContentReview.APPROVED }.let { n -> if (n == 0) emptyList() else listOf("$n letter sounds") }

    /** Content defects as readable messages; an empty list means the content is valid. Run by a unit test. */
    fun problems(): List<String> = buildList {
        if (paths.isNotEmpty() && paths.flatMap { it.journeys }.sorted() != journeys.map { it.id }.sorted()) add("every journey must be on one path")
        val known = phonemes.map { it.id }
        if (known.size != known.toSet().size) add("duplicate phoneme ids")
        for (p in phonemes) {
            if (p.ipa.isBlank() || p.example.isBlank() || p.guide.isBlank()) add("sound ${p.id}: needs ipa, example and guide")
            if (p.ipa.endsWith("ə") || p.ipa.endsWith("ʌ") && p.kind != PhonemeKind.VOWEL) add("sound ${p.id}: has an extra vowel")
        }
        val signed = journeys.map { Triple(it.id, it.review, it.reviewedBy) } + phonemes.map { Triple("sound ${it.id}", it.review, it.reviewedBy) }
        signed.forEach { (id, review, by) -> if (review != ContentReview.DRAFT && by.isBlank()) add("$id: $review needs the name of the reviewer") }
        // Which sound each letter was taught with, so a word cannot ask for a sound the child has not met.
        val taught = journeys.flatMap { it.items }.filter { it.sound.isNotBlank() }.associate { it.symbol to it.sound }
        val lessonWords = journeys.flatMap { it.items }.map { it.symbol }
        val freshWords = journeys.flatMap { it.items }.flatMap { it.fresh }
        for (w in newWords) {
            if (w.symbol in lessonWords || freshWords.any { it.symbol == w.symbol }) add("${w.id}: is in a lesson, so it is not new")
            if (w.symbol.any { it.toString() !in taught }) add("${w.id}: has a letter that was not taught")
            if (w.emoji.isBlank() || (journeys.flatMap { it.items }.filter { it.blend.isNotEmpty() } + newWords).count { it.emoji == w.emoji } != 1) add("${w.id}: needs a picture of its own")
        }
        journeys.flatMap { it.items }.mapNotNull { it.sentence }.let { s ->
            (newWho - s.map { it.who }.toSet()).forEach { add("new sentences: nothing is said about \"$it\" in a lesson") }
            (newWhere - s.map { it.where }.toSet()).forEach { add("new sentences: \"$it\" is not a place in a lesson") }
        }
        for (i in journeys.flatMap { it.items } + newWords + freshWords) {
            if (i.sound.isNotBlank() && i.sound !in known) add("${i.id}: unknown sound ${i.sound}")
            if (i.blend.isNotEmpty() && i.blend.size != i.symbol.length) add("${i.id}: needs one sound for each letter")
            i.blend.forEachIndexed { n, s ->
                if (s !in known) add("${i.id}: unknown sound $s")
                val letter = i.symbol.getOrNull(n)?.toString()
                if (letter in taught && taught[letter] != s) add("${i.id}: $letter was taught as ${taught[letter]}, not $s")
            }
        }
        for (j in journeys) {
            if (!j.steps.contains(StepKind.MEET) || j.items.none { it.isWide || it.blend.size > 3 } && !j.steps.contains(StepKind.TRACE)) add("${j.id}: needs MEET and TRACE steps")
            if (j.items.size != j.items.map { it.id }.toSet().size) add("${j.id}: duplicate item ids")
            for (i in j.items) {
                if (i.symbol.isBlank()) add("${i.id}: blank symbol")
                // Every word to read must be one the child has built and read, or a little word shown first.
                val met = journeys.takeWhile { it.id != j.id }.flatMap { it.items }.filter { it.blend.isNotEmpty() }.map { it.symbol }
                val words = i.words
                if (i.isText) words.filter { it !in met && it !in j.littleWords }.forEach { add("${i.id}: \"$it\" has not been taught") }
                i.story?.let { s ->
                    if (s.lines.size < 3) add("${i.id}: a story needs at least three lines")
                    for (q in listOf(s.first, s.later)) {
                        val said = q.ask.lowercase().split(Regex("[^a-z]+"))
                        if (q.answer in said) add("${i.id}: the question gives the answer away")
                        if (q.wrong.size != 2 || (q.wrong + q.answer).toSet().size != 3) add("${i.id}: a question needs three different answers")
                        (q.wrong + q.answer).filter { it !in met }.forEach { add("${i.id}: \"$it\" has not been taught") }
                        if (q.answer !in s.lines.getOrElse(q.line) { "" }.lowercase().split(Regex("[^a-z]+"))) add("${i.id}: line ${q.line} does not hold the answer")
                    }
                }
                val little = journeys.takeWhile { it.id != j.id }.plus(j).flatMap { it.items }.filter { it.gap != null }.map { it.symbol }
                if (i.teams.isNotEmpty()) addAll(LetterTeams.problems(i.id, i.teams, taught.keys))
                i.hands?.let { addAll(HandsOnTasks.problems(i.id, it)) }
                i.experiment?.let { addAll(Experiments.problems(i.id, it)) }
                if (i.truths.isNotEmpty()) {
                    val before = journeys.takeWhile { it.id != j.id }.flatMap { it.items }
                    addAll(Truths.problems(i.id, i.truths, (met + little + before.flatMap { it.fresh }.map { it.symbol }).toSet()))
                }
                i.gap?.let { g ->
                    if (g.text.split(Gap.HOLE).size != 2) add("${i.id}: the sentence needs one gap")
                    if (g.wrong.size != 2 || (g.wrong + i.symbol).toSet().size != 3) add("${i.id}: a gap needs three different words")
                    val rest = g.text.replace(Gap.HOLE, "").lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
                    (rest + g.wrong).filter { it !in met && it !in little }.forEach { add("${i.id}: \"$it\" has not been taught") }
                }
                if (i.fresh.isNotEmpty()) {
                    if (i.fresh.size < 3 || i.fresh.map { it.emoji }.toSet().size != i.fresh.size) add("${i.id}: needs three words with different pictures")
                    // One that is taught or used twice would be remembered and not read.
                    i.fresh.filter { w -> w.symbol in lessonWords || freshWords.count { it.symbol == w.symbol } > 1 }.forEach { add("${i.id}: \"${it.symbol}\" is not new") }
                    i.fresh.filter { w -> w.symbol.any { it.toString() !in taught } }.forEach { add("${i.id}: \"${it.symbol}\" has a letter that was not taught") }
                }
                if (i.chain.isNotEmpty()) {
                    if (i.chain.size < 3) add("${i.id}: a chain needs at least three words")
                    i.chain.filter { it.symbol !in met }.forEach { add("${i.id}: \"${it.symbol}\" has not been taught") }
                    i.chain.zipWithNext().filter { (a, b) -> WordChain.place(a.symbol, b.symbol) == null }.forEach { (a, b) -> add("${i.id}: ${a.symbol} and ${b.symbol} must differ in one letter") }
                }
                i.sentence?.let { s ->
                    if (listOf(s.who, s.link, s.where).any { it !in words }) add("${i.id}: the sentence does not match its parts")
                    if (s.who == s.where) add("${i.id}: needs two different words")
                }
                i.idea?.let { addAll(NumberIdeas.problems(i.id, it)) }
                i.sorting?.let { addAll(SortingQuestions.problems(i.id, it)) }
                i.sums?.let { s ->
                    if (s.low < 2 || s.high > 20 || s.low > s.high) add("${i.id}: sums must stay between 2 and 20")
                    // Each step asks a different sum, so the last one cannot be answered from the first.
                    val asked = j.steps.count { it in QuestionFactory.sumSteps }
                    if (s.facts().size < asked) add("${i.id}: needs at least $asked different sums")
                    if (s.kinds.isEmpty() || SumKind.PARTS in s.kinds && s.kinds.size > 1) add("${i.id}: these kinds of sum do not go together")
                    if (StepKind.PROBLEM in j.steps) for (k in s.kinds) {
                        if (s.problems.none { it.kind == k }) add("${i.id}: no word problem for $k")
                        if (s.facts(k).none(QuestionFactory::fitsAProblem)) add("${i.id}: no sum fits a word problem for $k")
                    }
                    for (p in s.problems) {
                        if (p.text.split("{a}").size != 2 || p.text.split("{b}").size != 2 || p.text.indexOf("{a}") > p.text.indexOf("{b}")) add("${i.id}: \"${p.text}\" needs {a}, then {b}, once each")
                        if (!p.text.endsWith("?") || p.emoji.isBlank()) add("${i.id}: \"${p.text}\" needs a question and a picture")
                        if (Regex("\\d").containsMatchIn(p.text)) add("${i.id}: \"${p.text}\" has a fixed number in it")
                    }
                }
                if (i.emoji.isBlank()) add("${i.id}: no picture")
                i.quiz?.let { addAll(Quizzes.problems(i.id, it)) }
                if (i.confusableWith.size != i.confusableWith.toSet().size) add("${i.id}: duplicate look-alikes")
                if (i.symbol in i.confusableWith) add("${i.id}: lists itself as a look-alike")
                if (i.confusableWith.any { c -> j.items.none { it.symbol == c } }) add("${i.id}: look-alike not in this journey")
            }
        }
    }

    companion object {
        private fun JSONObject?.words(name: String): List<String> = this?.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()

        private fun things(a: JSONArray) = (0 until a.length()).map { a.getJSONArray(it) }.map { Thing(it.getString(0), it.getString(1)) }

        private fun sorting(o: JSONObject) = Sorting(o.getString("ask"), o.getString("odd"), o.getJSONArray("groups").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.map { g ->
            Group(g.getString("name"), g.optString("emoji"), g.getString("ask"), g.getString("fact"), g.getString("why"), things(g.getJSONArray("things")), things(g.getJSONArray("new")))
        }, o.optBoolean("listen"), o.optJSONObject("beats")?.let { b -> b.keys().asSequence().associateWith { w -> Beats(w, b.getString(w).split("-")) } } ?: emptyMap(), o.optBoolean("measures"))

        private fun hands(o: JSONObject) = HandsOn(o.getString("teach"), o.getString("hint"),
            o.optJSONArray("blocks")?.let { it.getInt(0)..it.getInt(1) },
            o.optJSONArray("orders")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty().map { Order(it.getString("ask"), it.optJSONArray("things")?.let(::things).orEmpty()) },
            o.optBoolean("turned"), o.optInt("clock"), o.optBoolean("later"), o.optJSONArray("prices")?.let { it.getInt(0)..it.getInt(1) }, Money.valueOf(o.optString("money", "PAY")), o.optString("shapes").takeIf { it.isNotEmpty() }?.let(ShapeGoal::valueOf))

        private fun quiz(o: JSONObject) = Quiz(
            o.getString("teach"), o.getString("hint"), Skill.valueOf(o.getString("skill")),
            o.getJSONArray("show").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.map { Thing(it.getString("text"), it.getString("emoji")) },
            o.getJSONArray("cards").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.map { QuizCard(it.getString("emoji"), it.getString("ask"), it.optString("text"), it.getString("right"), it.words("wrong"), it.getString("because"), it.optInt("line", -1),
                it.optJSONArray("chart")?.let { a -> (0 until a.length()).map { n -> a.getJSONObject(n) } }.orEmpty().map { r -> ChartRow(r.getString("emoji"), r.getString("text"), r.getInt("count")) }, it.optBoolean("tally")) },
            o.optBoolean("same_sound"), o.words("tale"),
        )

        private fun choice(o: JSONObject) = Choice(o.getString("ask"), o.getString("right"), o.words("wrong"), o.words("why_not"))

        private fun experiment(o: JSONObject) = Experiment(
            o.getString("setup"), o.getString("place"),
            o.getJSONArray("actors").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.map { x ->
                fun JSONArray.pose() = Pose(getDouble(0).toFloat(), getDouble(1).toFloat(), getDouble(2).toFloat(), getDouble(3).toFloat())
                Actor(x.getString("name"), x.optString("emoji"), x.getJSONArray("at").let { p -> (0 until p.length()).map { p.getJSONArray(it).pose() } })
            },
            o.words("moments"), o.words("shows"), choice(o.getJSONObject("guess")), choice(o.getJSONObject("explain")), o.getString("because"),
            choice(o.getJSONObject("apply")), o.getString("applied"), o.getString("home"),
        )

        /**
         * Reads learning_journeys.json. Content is data: adding a journey or item needs no code.
         * A broken file throws, so tests catch it before a child does.
         */
        fun parse(json: String): Content {
            val root = JSONObject(json)
            // Anything unclear counts as not reviewed.
            fun review(o: JSONObject) = runCatching { ContentReview.valueOf(o.getString("review")) }.getOrDefault(ContentReview.DRAFT)
            val js = root.getJSONArray("journeys")
            // Sentences reuse the pictures of the words they are made of.
            val words = (0 until js.length()).flatMap { ji ->
                js.getJSONObject(ji).getJSONArray("items").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            }.filter { it.has("blend") }.associateBy { it.getString("symbol") }
            val pictures = words.mapValues { it.value.getString("emoji") }
            val journeys = (0 until js.length()).map { ji ->
                val j = js.getJSONObject(ji)
                val st = j.getJSONArray("steps")
                val items = j.getJSONArray("items")
                val problems = j.optJSONArray("problems")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
                    .map { WordProblem(SumKind.valueOf(it.getString("kind")), it.getString("emoji"), it.getString("text")) }
                Journey(
                    id = j.getString("id"), title = j.getString("title"), emoji = j.optString("emoji"),
                    blurb = j.optString("blurb"),
                    steps = (0 until st.length()).map { StepKind.valueOf(st.getString(it)) },
                    items = (0 until items.length()).map { ii ->
                        val o = items.getJSONObject(ii)
                        val cw = if (o.has("confusable")) o.getJSONArray("confusable") else null
                        val sentence = o.optJSONObject("sentence")?.let { s ->
                            val who = s.getString("who"); val where = s.getString("where")
                            Sentence(who, pictures.getValue(who), s.getString("link"), where, pictures.getValue(where))
                        }
                        val story = o.optJSONObject("story")?.let { s ->
                            fun texts(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
                            fun question(name: String) = s.getJSONObject(name).let { StoryQuestion(it.getString("ask"), it.getString("answer"), texts(it.getJSONArray("wrong")), it.getInt("line")) }
                            Story(texts(s.getJSONArray("lines")), question("first"), question("later"))
                        }
                        LearningItem(
                            id = o.getString("id"), symbol = o.getString("symbol"), cue = o.optString("cue"),
                            emoji = sentence?.let { it.whoEmoji + it.whereEmoji } ?: o.optString("emoji"),
                            sentence = sentence,
                            story = story,
                            idea = o.optJSONObject("idea")?.let { s ->
                                NumberIdea(IdeaKind.valueOf(s.getString("kind")), s.getInt("low"), s.getInt("high"), s.optInt("step", 1), s.getString("teach"),
                                    s.getJSONArray("example").let { a -> (0 until a.length()).map { a.getInt(it) } }, s.optString("story"), s.optString("story_emoji"))
                            },
                            sorting = o.optJSONObject("sorting")?.let(::sorting),
                            experiment = o.optJSONObject("experiment")?.let(::experiment),
                            teams = o.optJSONArray("teams")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty().map { t ->
                                LetterTeam(t.getString("letters"), t.getJSONArray("words").let { a -> (0 until a.length()).map { a.getJSONArray(it) } }
                                    .map { TeamWord(it.getString(0).split("-"), it.getString(1), it.optBoolean(2, true)) })
                            },
                            hands = o.optJSONObject("hands")?.let(::hands),
                            quiz = o.optJSONObject("quiz")?.let(::quiz),
                            truths = o.optJSONArray("truths")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty().map { Truth(it.getString("right"), it.words("wrong"), it.optString("text")) },
                            sums = o.optJSONObject("sums")?.let { s ->
                                val kinds = s.getJSONArray("kinds").let { a -> (0 until a.length()).map { SumKind.valueOf(a.getString(it)) } }
                                SumRule(kinds, s.getInt("low"), s.getInt("high"), problems.filter { it.kind in kinds })
                            },
                            confusableWith = cw?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                            quantity = o.optInt("quantity", 0),
                            sound = o.optString("sound"),
                            blend = if (o.has("blend")) o.getJSONArray("blend").let { a -> (0 until a.length()).map { a.getString(it) } } else emptyList(),
                            soundAtEnd = o.optString("sound_at") == "end",
                            gap = o.optJSONObject("gap")?.let { g -> Gap(g.getString("text"), g.getJSONArray("wrong").let { a -> (0 until a.length()).map { a.getString(it) } }) },
                            fresh = o.optJSONArray("words")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty().map { w ->
                                LearningItem("fresh:${w.getString("symbol")}", w.getString("symbol"), "", w.getString("emoji"), emptyList(), 0,
                                    blend = w.getJSONArray("blend").let { a -> (0 until a.length()).map { a.getString(it) } })
                            },
                            chain = o.optJSONArray("chain")?.let { a -> (0 until a.length()).map { words.getValue(a.getString(it)) } }.orEmpty().map { w ->
                                LearningItem(w.getString("id"), w.getString("symbol"), "", w.getString("emoji"), emptyList(), 0,
                                    blend = w.getJSONArray("blend").let { a -> (0 until a.length()).map { a.getString(it) } })
                            },
                        )
                    },
                    traceInputPrefix = j.optString("trace_prefix"),
                    review = review(j), reviewedBy = j.optString("reviewed_by"),
                    littleWords = j.optJSONArray("little_words")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                )
            }
            val ph = root.optJSONArray("phonemes")
            val phonemes = (0 until (ph?.length() ?: 0)).map { n ->
                val o = ph!!.getJSONObject(n)
                Phoneme(o.getString("id"), o.getString("ipa"), PhonemeKind.valueOf(o.getString("kind")), o.getString("example"), o.getString("guide"),
                    review(o), o.optString("reviewed_by"))
            }
            return Content(root.getString("schema_version"), root.optString("review_status", "draft"), journeys, phonemes,
                root.optJSONArray("paths")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty().map { p ->
                    LearningPath(p.getString("id"), p.getString("title"), p.optString("emoji"), p.getJSONArray("journeys").let { a -> (0 until a.length()).map { a.getString(it) } }, p.optInt("turn", LearningPath.TURN))
                },
                root.optJSONArray("new_words")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty().map { w ->
                    LearningItem("new:${w.getString("symbol")}", w.getString("symbol"), "", w.getString("emoji"), emptyList(), 0,
                        blend = w.getJSONArray("blend").let { a -> (0 until a.length()).map { a.getString(it) } })
                },
                root.optJSONObject("new_sentences").words("who"), root.optJSONObject("new_sentences").words("where"))
        }
    }
}

/** A multiple-choice question made from content, with a hint and a teaching explanation. */
data class Question(
    val kind: StepKind,
    val prompt: String,
    /** Big thing to show above the options (an emoji row, a word), may be empty. */
    val stimulus: String,
    val options: List<String>,
    val answerIndex: Int,
    val hint: String,
    /** Said after a wrong answer: teaches the next step rather than just saying "wrong". */
    val explanation: String,
    /** Said after a right answer, so the child hears the fact again: "Wonderful! B is for Ball." */
    val praise: String = "",
    /** What the voice says when it differs from [prompt]. Words only, and never the answer. */
    val speak: String = "",
    /** Used instead of [speak] when every sound in it has a real recording. */
    val script: List<Say> = emptyList(),
    /** For picture options: the word a child would say for each one, in the same order as [options]. */
    val said: List<String> = emptyList(),
    /** False when the question itself names the answer aloud, so repeating it would prove nothing. */
    val canSay: Boolean = true,
    /** Used instead of [prompt] and [stimulus] when the phone cannot speak, the sound is off, or a sound has no recording. */
    val quietPrompt: String = "",
    val quietStimulus: String = "",
    /** Pictures that would give the answer to anyone who can count. Shown only with the hint or after a wrong answer. */
    val hintPicture: String = "",
    /** Drawn above the options. */
    val dots: Dots? = null,
    val line: NumberLine? = null,
    /** Lines measured with blocks, drawn one above the other. */
    val bars: List<Int> = emptyList(),
    val clock: ClockTime? = null,
    val figure: Figure? = null,
    /** What is true of each option, in the same order. Said after that option was picked by mistake. */
    val why: List<String> = emptyList(),
    /** For clapping games: the words to clap. They give the answer, so they are shown only with the hint or after a wrong answer. */
    val beats: List<Beats> = emptyList(),
) {
    /** The recordings this question needs to be asked by ear. */
    val sounds: List<String> get() = script.filterIsInstance<Say.Sound>().map { it.phoneme }
}

/** Stars for a finished lesson. Effort always earns one; doing it alone earns more. Never based on speed. */
object Stars {
    fun forLesson(answers: List<Boolean>, hints: Int): Int = when {
        answers.isNotEmpty() && answers.all { it } && hints == 0 -> 3
        answers.isNotEmpty() && answers.count { it } * 2 >= answers.size -> 2
        else -> 1
    }
}
