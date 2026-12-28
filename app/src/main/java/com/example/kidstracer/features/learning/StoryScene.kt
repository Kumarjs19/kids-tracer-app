package com.example.kidstracer.features.learning

/** One line of a story as a little picture show, for after the child has read it alone. */
data class StoryScene(val line: String, /** In the order of the line. [NOT] stands before what is not so. */ val pictures: List<String>) {
    companion object {
        const val NOT = "🚫"

        /** Every word with a picture gets its own; other words are only heard. */
        fun of(story: Story, pictures: Map<String, String>): List<StoryScene> = story.lines.map { l ->
            StoryScene(l, l.lowercase().split(Regex("[^a-z]+")).mapNotNull { if (it == "not") NOT else pictures[it] })
        }
    }
}
