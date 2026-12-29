package com.example.kidstracer.features.learning

/** One line of a story as a little picture show, for after the child has read it alone. */
data class StoryScene(
    val line: String,
    /** In the order of the line. [NOT] stands before what is not so. */
    val pictures: List<String>,
    /** Set when the line says where someone is, so the pictures can be put there. */
    val place: Place? = null,
    /** Someone runs, so the picture moves. */
    val runs: Boolean = false,
) {
    enum class Spot { ON, IN, /** "Not in the bus": next to it, which is what a child would see. */ BESIDE }
    data class Place(val who: String, val spot: Spot, val where: String)

    companion object {
        const val NOT = "🚫"

        /** Every word with a picture gets its own; other words are only heard. */
        fun of(story: Story, pictures: Map<String, String>): List<StoryScene> = of(story.lines, pictures)

        fun of(lines: List<String>, pictures: Map<String, String>): List<StoryScene> = lines.map { l ->
            val words = l.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
            val link = words.indexOfFirst { it == "in" || it == "on" }
            val who = words.take(link.coerceAtLeast(0)).firstNotNullOfOrNull { pictures[it] }
            // The last one: "in a red cab" is about the cab.
            val where = if (link < 0) null else words.drop(link).mapNotNull { pictures[it] }.lastOrNull()
            val spot = if ("not" in words) Spot.BESIDE else if (link >= 0 && words[link] == "on") Spot.ON else Spot.IN
            StoryScene(l, words.mapNotNull { if (it == "not") NOT else pictures[it] }, if (who != null && where != null) Place(who, spot, where) else null, "run" in words)
        }
    }
}
