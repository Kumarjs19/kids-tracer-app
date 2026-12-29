package com.example.kidstracer.features.worksheet.engine

/** The seven stages from the first line to writing alone, in the order they are learnt. None is locked: a child who can already write starts further on. */
enum class WritingStage(val title: String, val emoji: String, val about: String) {
    HANDS("Warm up your hand", "🖐️", "Long lines and waves"),
    SHAPES("Curves and shapes", "🔵", "Round, square, pointed"),
    LETTERS("Letters and numbers", "🔤", "One at a time"),
    TOGETHER("Letters together", "🧩", "sh, ch, ee"),
    WORDS("Words", "🐱", "cat, sun, fish"),
    SENTENCES("Sentences", "📏", "On the lines, with spaces"),
    ALONE("On your own", "✏️", "No grey letters"),
}

/** One short piece of practice. [input] is what an [AssignmentSpec] takes. For [LINES] and [ALONE] it is the text itself. */
class WritingStep(val id: String, val stage: WritingStage, val title: String, val kind: Kind, val input: String, val repeats: Int = 1, val picture: String = "") {
    enum class Kind {
        /** Letter by letter over the grey ones; strokes, order and direction are checked. */
        TRACE,
        /** A sentence on the lines: first over the grey letters, then underneath without them. */
        LINES,
        /** Written without seeing it first, and then held next to the model. */
        ALONE,
        /** A sentence of the child's own. There is no model, so a grown-up reads it. */
        OWN,
    }
}

/** The steps. The texts are a draft until a teacher has checked them. */
object WritingPath {
    val steps: List<WritingStep> = buildList {
        fun trace(stage: WritingStage, vararg inputs: Pair<String, String>, repeats: Int = 1) = inputs.forEach { (title, input) -> add(WritingStep("${stage.name.lowercase()}:$input", stage, title, WritingStep.Kind.TRACE, input, repeats)) }
        trace(WritingStage.HANDS, "Across and down" to "#horizontal #vertical", "Up and down hills" to "#slant #zigzag", "Waves" to "#wave #loops", repeats = 2)
        trace(WritingStage.SHAPES, "Round" to "#arch #circle", "Corners" to "#square #rectangle", "Points" to "#triangle #star", repeats = 2)
        // Letters that are made the same way are learnt together.
        listOf("l i t", "c o a", "d g q", "n m r", "h b p", "u y j", "e s f", "v w x", "k z", "L T I", "H E F", "A V W", "X Y Z", "M N K", "C O G", "Q S", "U J", "D P", "B R", "1 4 7", "0 6 9", "8 3", "2 5", "+ − =")
            .forEach { trace(WritingStage.LETTERS, it.replace(" ", "  ") to it, repeats = 2) }
        listOf("sh ch th", "ck ng", "an at", "ee oo", "ll ss ff").forEach { trace(WritingStage.TOGETHER, it.replace(" ", "  ") to it) }
        listOf("cat sun hen", "dog cup bus", "fish ship", "the my we", "Mum Dad", "2+1=3 4−1=3").forEach { trace(WritingStage.WORDS, it.replace(" ", "  ") to it) }
        listOf("I can run.", "The cat sat.", "Is it hot?", "My dog is big.", "Look at the sun!", "We like to read.", "Anu has a red bag.", "Can you see me?", "A fish can swim.", "Mum and I sing.").forEach { add(WritingStep("sentences:$it", WritingStage.SENTENCES, it, WritingStep.Kind.LINES, it)) }
        listOf("a" to "🍎", "d" to "🥁", "s" to "☀️", "b" to "⚽", "m" to "🌙", "h" to "🏠").forEach { (t, p) -> add(WritingStep("alone:$t", WritingStage.ALONE, "The letter for $p", WritingStep.Kind.ALONE, t, picture = p)) }
        listOf("cat" to "🐱", "sun" to "☀️", "dog" to "🐶", "fish" to "🐟", "bus" to "🚌", "hen" to "🐔", "ship" to "🚢", "tree" to "🌳").forEach { (t, p) -> add(WritingStep("alone:$t", WritingStage.ALONE, "The word for $p", WritingStep.Kind.ALONE, t, picture = p)) }
        listOf("🐶", "🌧️", "🎂", "🏠").forEach { add(WritingStep("own:$it", WritingStage.ALONE, "Your own sentence $it", WritingStep.Kind.OWN, "", picture = it)) }
    }

    fun of(stage: WritingStage): List<WritingStep> = steps.filter { it.stage == stage }
    fun step(id: String): WritingStep? = steps.firstOrNull { it.id == id }

    /** The first step that is not done yet, after the last one that is. A child who began at the words is not sent back to the lines. */
    fun next(done: Set<String>): WritingStep? {
        val last = steps.indexOfLast { it.id in done }
        return steps.drop(last + 1).firstOrNull() ?: steps.firstOrNull { it.id !in done }
    }
}
