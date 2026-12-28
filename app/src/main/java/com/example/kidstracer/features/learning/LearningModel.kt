package com.example.kidstracer.features.learning

import org.json.JSONObject

/** How well a child knows one thing. Never speed: only understanding, independence and recall after a gap. */
enum class Mastery(val label: String, val blurb: String) {
    INTRODUCED("Introduced", "Has seen it"),
    PRACTISING("Practising", "Needs help"),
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
    /** See a word and pick its picture. */
    READ("Read it"),
}

/** One thing to learn: a letter, a number. All wording comes from the content file, not from code. */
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
    /** How the letter sound is spoken by the voice, e.g. "buh". An approximation that needs checking on a phone and by a teacher. */
    val sound: String = "",
    /** For a word: the sounds of its letters in order, spoken one by one, e.g. kuh, ah, tuh. */
    val blend: List<String> = emptyList(),
)

data class Journey(
    val id: String,
    val title: String,
    val emoji: String,
    val blurb: String,
    val steps: List<StepKind>,
    val items: List<LearningItem>,
    /** What to type into the worksheet/tracing engine for one item. */
    val traceInputPrefix: String,
)

data class Content(val schemaVersion: String, val reviewStatus: String, val journeys: List<Journey>) {
    fun journey(id: String): Journey? = journeys.firstOrNull { it.id == id }

    /** Content defects as readable messages; an empty list means the content is valid. Run by a unit test. */
    fun problems(): List<String> = buildList {
        for (j in journeys) {
            if (!j.steps.contains(StepKind.MEET) || !j.steps.contains(StepKind.TRACE)) add("${j.id}: needs MEET and TRACE steps")
            if (j.items.size != j.items.map { it.id }.toSet().size) add("${j.id}: duplicate item ids")
            for (i in j.items) {
                if (i.symbol.isBlank()) add("${i.id}: blank symbol")
                if (i.emoji.isBlank()) add("${i.id}: no picture")
                if (i.confusableWith.size != i.confusableWith.toSet().size) add("${i.id}: duplicate look-alikes")
                if (i.symbol in i.confusableWith) add("${i.id}: lists itself as a look-alike")
                if (i.confusableWith.any { c -> j.items.none { it.symbol == c } }) add("${i.id}: look-alike not in this journey")
            }
        }
    }

    companion object {
        /**
         * Reads learning_journeys.json. Content is data: adding a journey or item needs no code.
         * A broken file throws, so tests catch it before a child does.
         */
        fun parse(json: String): Content {
            val root = JSONObject(json)
            val js = root.getJSONArray("journeys")
            val journeys = (0 until js.length()).map { ji ->
                val j = js.getJSONObject(ji)
                val st = j.getJSONArray("steps")
                val items = j.getJSONArray("items")
                Journey(
                    id = j.getString("id"), title = j.getString("title"), emoji = j.optString("emoji"),
                    blurb = j.optString("blurb"),
                    steps = (0 until st.length()).map { StepKind.valueOf(st.getString(it)) },
                    items = (0 until items.length()).map { ii ->
                        val o = items.getJSONObject(ii)
                        val cw = if (o.has("confusable")) o.getJSONArray("confusable") else null
                        LearningItem(
                            id = o.getString("id"), symbol = o.getString("symbol"), cue = o.optString("cue"),
                            emoji = o.optString("emoji"),
                            confusableWith = cw?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                            quantity = o.optInt("quantity", 0),
                            sound = o.optString("sound"),
                            blend = if (o.has("blend")) o.getJSONArray("blend").let { a -> (0 until a.length()).map { a.getString(it) } } else emptyList(),
                        )
                    },
                    traceInputPrefix = j.optString("trace_prefix"),
                )
            }
            return Content(root.getString("schema_version"), root.optString("review_status", "draft"), journeys)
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
    /** What the voice says when it differs from [prompt] (for example the sound to listen to). Never contains the answer. */
    val speak: String = "",
    /** For picture options: the word a child would say for each one, in the same order as [options]. */
    val said: List<String> = emptyList(),
    /** False when the question itself names the answer aloud, so repeating it would prove nothing. */
    val canSay: Boolean = true,
    /** Used instead of [prompt] and [stimulus] when the phone cannot speak or the sound is off. */
    val quietPrompt: String = "",
    val quietStimulus: String = "",
)

/** Stars for a finished lesson. Effort always earns one; doing it alone earns more. Never based on speed. */
object Stars {
    fun forLesson(answers: List<Boolean>, hints: Int): Int = when {
        answers.isNotEmpty() && answers.all { it } && hints == 0 -> 3
        answers.isNotEmpty() && answers.count { it } * 2 >= answers.size -> 2
        else -> 1
    }
}
