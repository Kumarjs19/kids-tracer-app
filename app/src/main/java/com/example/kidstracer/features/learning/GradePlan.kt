package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * A ready-made list of lesson groups for each school year, as a starting point for a teacher or parent. It is the app's own order and
 * was not checked against ICSE or any other syllabus.
 */
enum class Grade(val label: String, val journeys: List<String>) {
    KG("KG", listOf("letters_to_reading", "listening_games", "letter_sounds", "blend_and_read", "little_words", "listening_stories", "numbers_to_maths", "shapes_and_measuring", "world_around_us", "my_body", "animal_life", "safe_and_well")),
    ONE("Grade 1", listOf("first_sentences", "first_stories", "more_listening", "more_words", "word_changes", "more_little_words", "numbers_to_20", "number_line", "number_bonds", "adding_and_taking_away", "zero_and_signs", "measure_and_order", "geometry", "try_and_see", "first_grammar", "fruits_and_seeds", "plant_life", "weather_and_seasons", "made_of", "talk_and_team", "days_and_months")),
    TWO("Grade 2", listOf("new_words_alone", "read_and_think", "more_sentences", "good_sentences", "more_listening_stories", "more_stories", "read_and_find_out", "longer_words", "letter_teams", "word_meanings", "number_patterns", "tens_and_ones", "same_groups", "story_sums", "charts_and_measures", "halves_and_quarters", "clock_and_coins", "our_india", "light_sound_air", "solar_system", "step_by_step", "shape_algebra", "area"));

    companion object {
        /** From what a grown-up typed in the profile: "Grade 1", "2nd", "UKG", "class 1 B". Null when it is another year. */
        fun of(text: String): Grade? = text.lowercase().let { t ->
            val n = Regex("\\d+").find(t)?.value
            if (n == "1") ONE else if (n == "2") TWO else if (n == null && listOf("kg", "kinder", "nursery").any { it in t }) KG else null
        }
    }
}

/** [name] is what the child sees. [journeys] can be changed by a grown-up. */
data class StudyPlan(val name: String, val journeys: List<String>) {
    /**
     * Lessons that the app teaches before the first planned one of each subject, and that the child has not learned yet. A child whose
     * starting place was found begins there. This is advice for the grown-up and locks nothing.
     */
    fun before(content: Content, records: Map<String, ItemRecord>, starts: Map<String, String>): List<Journey> = content.paths.flatMap { p ->
        val first = p.journeys.indexOfFirst { it in journeys }; val from = p.journeys.indexOf(starts[p.id]).coerceAtLeast(0)
        if (first <= from) emptyList() else p.journeys.subList(from, first).mapNotNull(content::journey)
            .filter { j -> j.items.count { (records[it.id]?.level ?: Mastery.INTRODUCED) >= Mastery.DEVELOPING } * 2 < j.items.size }
    }
}

/**
 * The plan that a grown-up gave to a child. With a plan, new lessons come from it first. Everything else stays open:
 * a child who wants more can always go on.
 */
class PlanBook(private val store: KeyValueStore) {
    fun of(learner: String): StudyPlan? = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return null); val a = o.getJSONArray("ids")
        StudyPlan(o.getString("name"), (0 until a.length()).map { a.getString(it) }).takeIf { it.journeys.isNotEmpty() }
    }.getOrNull()

    /** An empty plan is no plan. */
    fun save(learner: String, plan: StudyPlan?) =
        if (plan == null || plan.journeys.isEmpty()) forget(learner) else store.putString(key(learner), JSONObject().put("name", plan.name).put("ids", JSONArray(plan.journeys)).toString())

    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "study_plan_v1_$learner"
}
