package com.example.kidstracer.features

import com.example.kidstracer.features.learning.*
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Word chains, little words, read-along and today's plan. */
class WordsAndPlanTest {
    private class Store : KeyValueStore {
        val m = HashMap<String, Any>()
        override fun getString(key: String) = m[key] as String?
        override fun putString(key: String, value: String) { m[key] = value }
        override fun getInt(key: String, default: Int) = m[key] as Int? ?: default
        override fun putInt(key: String, value: Int) { m[key] = value }
        override fun getLong(key: String, default: Long) = m[key] as Long? ?: default
        override fun putLong(key: String, value: Long) { m[key] = value }
        override fun remove(key: String) { m.remove(key) }
    }

    private val content = Content.parse(
        listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map { File(it) }.first { it.exists() }.readText()
    )
    private val chains = content.journey("word_changes")!!
    private val little = listOf("little_words", "more_little_words").map { content.journey(it)!! }
    private val letters = content.sounds.keys.flatMap { it.toList() }.toSet()

    // ---- word chains ----
    @Test fun oneLetterChangesEachTimeAndTheChoiceIsFair() {
        assertEquals(listOf(null, 1, 0, null), listOf(WordChain.place("cat", "cat"), WordChain.place("bag", "bug"), WordChain.place("cat", "hat"), WordChain.place("cat", "bug")))
        for (i in chains.items) for (seed in 1..30) {
            val c = WordChain.changes(i.chain, letters, Random(seed))
            assertEquals(i.chain.size - 1, c.size)
            for (x in c) {
                assertEquals(x.to.symbol, x.from.symbol.replaceRange(x.place, x.place + 1, x.answer.toString()))
                assertEquals(3, x.tiles.toSet().size); assertTrue(x.answer in x.tiles)
                assertFalse("the old letter is no choice", x.from.symbol[x.place] in x.tiles)
                assertEquals("all vowels or none", 1, x.tiles.map { it in WordChain.VOWELS }.toSet().size)
                assertFalse("c and k sound the same", x.tiles.containsAll(listOf('c', 'k')))
            }
        }
        val parts = chains.items.flatMap { WordChain.changes(it.chain, letters, Random(1)) }.map { it.part }.toSet()
        assertEquals("the change is not always in one place", setOf("start", "middle", "end"), parts)
    }

    @Test fun aChainEndsWithReadingAnEarlierWordOfIt() {
        for (i in chains.items) {
            assertEquals(listOf(StepKind.MEET, StepKind.CHANGE, StepKind.READ), QuestionFactory.lessonSteps(chains, i))
            for (seed in 1..20) {
                val q = QuestionFactory.forStep(StepKind.READ, i, chains.items, Random(seed))!!
                assertEquals(3, q.options.size); assertNotEquals(i.chain.last().symbol, q.stimulus)
                assertEquals(q.stimulus, i.chain.first { it.emoji == q.options[q.answerIndex] }.symbol)
            }
        }
        assertEquals(Skill.BUILDING, Skill.of(StepKind.CHANGE, chains.items[0], false)); assertEquals(Skill.READING, Skill.of(StepKind.READ, chains.items[0], false))
    }

    @Test fun aBrokenChainOrGapIsFound() {
        fun with(j: Journey, i: LearningItem) = content.copy(paths = emptyList(), journeys = content.journeys.takeWhile { it.id != j.id } + j.copy(items = listOf(i))).problems()
        val c = chains.items.first { it.chain.size > 3 }
        assertTrue(with(chains, c.copy(chain = c.chain.take(1) + c.chain.drop(2))).any { "one letter" in it } || c.chain[0].symbol.drop(1) == c.chain[2].symbol.drop(1))
        assertTrue(with(chains, c.copy(chain = c.chain.take(2))).any { "three words" in it })
        val the = little[0].items[0]
        assertTrue(with(little[0], the.copy(gap = Gap("The cat is on the bed.", the.gap!!.wrong))).any { "one gap" in it })
        assertTrue(with(little[0], the.copy(gap = the.gap!!.copy(wrong = listOf("the", "is")))).any { "three different" in it })
        assertTrue(with(little[0], the.copy(gap = Gap("The lion is on ___ bed.", the.gap!!.wrong))).any { "\"lion\"" in it })
    }

    // ---- little words ----
    @Test fun aLittleWordIsHeardFoundTracedAndUsed() {
        assertEquals(15, little.sumOf { it.items.size })
        for (j in little) for (i in j.items) {
            assertEquals(listOf(StepKind.MEET, StepKind.HEAR, StepKind.TRACE, StepKind.GAP), QuestionFactory.lessonSteps(j, i))
            for (seed in 1..20) {
                val h = QuestionFactory.forStep(StepKind.HEAR, i, j.items, Random(seed))!!
                assertEquals(3, h.options.size); assertEquals(i.symbol, h.options[h.answerIndex])
                val g = QuestionFactory.forStep(StepKind.GAP, i, j.items, Random(seed))!!
                assertEquals(i.symbol, g.options[g.answerIndex]); assertFalse("the voice does not give it away", i.gap!!.with(i.symbol) in g.speak)
            }
            assertEquals(Skill.LITTLE_WORDS, Skill.of(StepKind.GAP, i, false)); assertEquals(Skill.LITTLE_WORDS, Skill.of(StepKind.HEAR, i, false))
        }
        assertEquals("She is sad.", little[1].items.first { it.symbol == "she" }.gap!!.with("she"))
        val before = content.paths.first().journeys.takeWhile { it != "first_sentences" }.mapNotNull(content::journey).flatMap { it.items }.map { it.symbol }
        assertTrue("known before the first sentence", before.containsAll(content.journey("first_sentences")!!.littleWords))
    }

    // ---- words never seen before ----
    private val fresh = content.journey("new_words_alone")!!

    @Test fun newWordsAreNewDecodableAndNeverSaidFirst() {
        val taught = content.journeys.flatMap { it.items }.map { it.symbol }.toSet() + content.newWords.map { it.symbol }
        val words = fresh.items.flatMap { it.fresh }
        assertEquals(16, words.size); assertTrue(words.none { it.symbol in taught })
        val shown = fresh.items.joinToString(" ") { it.symbol }.lowercase().split(" ")
        assertTrue("the list does not name them", words.none { it.symbol in shown })
        for (i in fresh.items) for (seed in 1..20) {
            val q = QuestionFactory.decode(i, Random(seed))
            assertEquals(i.fresh.map { it.symbol }, q.map { it.stimulus })
            q.zip(i.fresh).forEach { (x, w) -> assertEquals(w.emoji, x.options[x.answerIndex]); assertEquals(3, x.options.toSet().size) }
        }
    }

    @Test fun aHeardWordIsTakenApart() {
        val asked = mutableSetOf<String>()
        for (i in fresh.items) for (seed in 1..60) {
            val q = QuestionFactory.forStep(StepKind.SPLIT, i, fresh.items, Random(seed))!!
            val w = i.fresh.single { it.emoji == q.stimulus }; val part = listOf("start", "middle", "end").single { it in q.prompt }; asked += part
            assertEquals(w.symbol[listOf("start", "middle", "end").indexOf(part)].toString(), q.options[q.answerIndex])
            assertEquals("only one letter fits", 1, q.options.count { it == q.options[q.answerIndex] }); assertEquals(3, q.options.toSet().size)
            assertFalse("the word is not written before the answer", w.symbol in (q.prompt + " " + q.hint).lowercase().split(Regex("[^a-z]+")))
            assertFalse("both would be right", q.options[q.answerIndex] in "ck" && q.options.containsAll(listOf("c", "k")))
        }
        assertEquals(3, asked.size)
        assertEquals(Skill.NEW_WORDS, Skill.of(StepKind.DECODE, fresh.items[0], false))
    }

    @Test fun aWordThatIsNotNewIsFound() {
        val i = fresh.items[0]
        fun with(w: List<LearningItem>) = content.copy(paths = emptyList(), journeys = content.journeys.map { j -> if (j.id == fresh.id) j.copy(items = j.items.map { if (it.id == i.id) it.copy(fresh = w) else it }) else j }).problems()
        val cat = content.journey("blend_and_read")!!.items[0]
        assertTrue(with(i.fresh + cat).any { "\"cat\" is not new" in it }); assertTrue(with(i.fresh + fresh.items[1].fresh[0]).any { "is not new" in it })
        assertTrue(with(i.fresh.take(2)).any { "three words" in it }); assertTrue(with(i.fresh + i.fresh[0].copy(symbol = "dat")).any { "different pictures" in it })
    }

    // ---- shapes and home activities ----
    @Test fun shapesAreMathsAndHaveTheirOwnTurn() {
        val shapes = content.journey("shapes_and_measuring")!!
        assertEquals(6, shapes.items.size); assertTrue(shapes.items.all { Skill.of(StepKind.SORT, it, false) == Skill.SHAPES })
        assertTrue(content.journey("world_around_us")!!.items.all { Skill.of(StepKind.SORT, it, false) == Skill.SORTING })
    }

    @Test fun homeActivitiesComeFromWhatWasHard() {
        fun r(id: String, s: Skill, right: Int, all: Int, helped: Int = 0) =
            rec(id, Mastery.PRACTISING, 5, 5).copy(skills = mapOf(s to SkillRecord(all, right, 0, 0, Mastery.PRACTISING, helped)))
        fun of(vararg l: ItemRecord, done: Set<Skill> = emptySet()) = HomeActivities.of(content, l.associateBy { it.itemId }, done)
        assertTrue(of().isEmpty()); assertTrue("one slip is no reason", of(r("letter:B", Skill.LETTERS, 4, 5)).isEmpty())
        val a = of(r("letter:B", Skill.LETTERS, 4, 5), r("letter:D", Skill.LETTERS, 2, 5), r("word:cat", Skill.READING, 5, 5, helped = 2), done = setOf(Skill.READING))
        assertEquals(listOf(Skill.LETTERS, Skill.READING), a.map { it.skill }); assertEquals(listOf(false, true), a.map { it.done })
        assertEquals("Needed help with: D, B.", a[0].because)
        val many = of(r("letter:B", Skill.LETTERS, 0, 9), r("number:1", Skill.NUMBERS, 0, 8), r("word:cat", Skill.READING, 0, 7), r("story:bus", Skill.STORIES, 0, 6), r("gone:x", Skill.TENS, 0, 99))
        assertEquals(listOf(Skill.LETTERS, Skill.NUMBERS, Skill.READING), many.map { it.skill })
        val every = Skill.values().map { s -> of(r("letter:B", s, 0, 5)).single() }
        assertEquals("each skill has its own", Skill.values().size, every.map { it.title }.toSet().size)
    }

    // ---- measuring, order and turned shapes ----
    private val hands = content.journey("measure_and_order")!!

    @Test fun linesAreMeasuredAndCompared() {
        val b = hands.items.mapNotNull { it.hands!!.blocks }; assertEquals(listOf(2..5, 4..9), b)
        for (r in b) for (seed in 1..60) {
            val l = HandsOnTasks.lengths(r, Random(seed)); assertEquals(3, l.toSet().size); assertTrue(l.all { it in r })
            val q = HandsOnTasks.differ(r, Random(seed))
            assertEquals("${q.bars.max() - q.bars.min()}", q.options[q.answerIndex]); assertEquals(3, q.options.toSet().size); assertTrue(q.options.all { it.toInt() > 0 })
            assertTrue(q.bars.all { it in r }); assertFalse("the question does not say it", q.prompt.any { it.isDigit() })
        }
        val i = hands.items.first { it.hands!!.blocks != null }
        assertEquals(listOf(StepKind.MEET, StepKind.LAY, StepKind.DIFFER), QuestionFactory.lessonSteps(hands, i)); assertEquals(Skill.SHAPES, Skill.of(StepKind.LAY, i, false))
    }

    @Test fun thingsArePutInTheOrderTheyReallyHave() {
        for (i in hands.items.filter { it.hands!!.orders.isNotEmpty() }) for (seed in 1..40) {
            val h = i.hands!!; val tasks = HandsOnTasks.orders(h, Random(seed)); assertEquals(3, tasks.size)
            for (t in tasks) {
                assertEquals(t.right.indices.toList(), t.right.sorted())
                if (t.things.isNotEmpty()) {
                    assertEquals(h.orders.single { it.ask == t.ask }.things, t.right.map { t.things[it] }); assertNotEquals("already in order", t.right.indices.toList(), t.right)
                } else {
                    val l = t.right.map { t.lengths[it] }; assertEquals(4, l.toSet().size)
                    assertEquals(if ("shortest to the longest" in t.ask) l.sorted() else l.sortedDescending(), l)
                    assertTrue("stays on the page", t.lengths.indices.all { t.starts[it] >= 0 && t.starts[it] + t.lengths[it] <= HandsOnTasks.WIDE })
                }
            }
        }
    }

    @Test fun aTurnedShapeIsStillThatShape() {
        for (seed in 1..60) {
            val tasks = HandsOnTasks.shapes(Random(seed)); assertEquals(3, tasks.map { it.target }.toSet().size)
            for (t in tasks) {
                assertEquals(6, t.shapes.size); assertTrue(t.right.size in 2..3); assertTrue("one is turned", t.right.any { t.shapes[it].turn != 0 })
                assertFalse("a square is a rectangle too", t.target == ShapeKind.RECTANGLE && t.shapes.any { it.kind == ShapeKind.SQUARE })
                assertTrue("the name is not said", t.shapes.none { t.target.label in it.spoken })
            }
        }
    }

    @Test fun theClockSaysOneTimeOnly() {
        assertEquals(listOf("12 o'clock", "quarter past 12", "half past 12", "quarter to 1", "1 o'clock", "quarter to 12"), listOf(0, 1, 2, 3, 4, 47).map { ClockTime(it).label })
        assertEquals("half way between 3 and 4", 105f, ClockTime(14).shortHand); assertEquals(180f, ClockTime(14).longHand); assertEquals(0, ClockTime(47).plus(1).quarters)
        assertEquals("The short hand points between 12 and 1. The long hand points to 6.", ClockTime(2).spoken)
        assertEquals("The short hand points just before 1. The long hand points to 9.", ClockTime(51).spoken)
        for (kind in 1..3) for (seed in 1..60) {
            val q = HandsOnTasks.readClock(kind, Random(seed)); assertEquals(3, q.map { it.clock }.toSet().size)
            for (x in q) { assertEquals(x.clock!!.label, x.options[x.answerIndex]); assertEquals(3, x.options.toSet().size) }
            val s = HandsOnTasks.setClock(kind, Random(seed)); assertTrue("never the time it starts at", s.none { it.quarters == 0 })
            for (l in listOf(s, q.map { it.clock!! })) { assertEquals(3, l.size); assertTrue(l.all { it.level <= kind }); assertTrue(l.any { it.level == kind }) }
        }
    }

    @Test fun laterMovesTheClockOn() {
        val hours = mapOf("half an hour" to 2, "one hour" to 4, "two hours" to 8)
        for (seed in 1..60) for (q in HandsOnTasks.later(2, Random(seed)).also { assertEquals(3, it.size) }) {
            val by = hours.entries.single { q.prompt.endsWith("is it ${it.key} later?") }.value
            assertEquals(q.clock!!.plus(by).label, q.options[q.answerIndex]); assertEquals(3, q.options.toSet().size); assertFalse(q.clock!!.label in q.options)
        }
    }

    @Test fun everyPriceCanBePaid() {
        for (i in content.journey("clock_and_coins")!!.items.filter { it.hands!!.prices != null }) for (seed in 1..40) {
            val h = i.hands!!; val p = HandsOnTasks.pay(h, Random(seed)); assertEquals(3, p.map { it.rupees }.toSet().size); assertEquals(3, p.map { it.thing }.toSet().size)
            assertTrue(p.all { it.rupees in h.prices!! && it.total > 0 && it.fewest == (h.money == Money.FEWEST) && (it.given > 0) == (h.money == Money.CHANGE) })
        }
        assertEquals("The sweet costs 7 rupees. You get 10 rupees. Give the change back.", Price(Thing("sweet", "🍬"), 7, 10).ask); assertEquals(3, Price(Thing("sweet", "🍬"), 7, 10).total)
        // Checked against every way to pay, not against the same rule.
        val best = IntArray(20) { if (it == 0) 0 else 99 }
        for (n in 1..19) for (c in HandsOnTasks.COINS) if (c <= n) best[n] = minOf(best[n], best[n - c] + 1)
        for (n in 1..19) { assertEquals(best[n], HandsOnTasks.fewest(n).size); assertEquals(n, HandsOnTasks.fewest(n).sum()) }
        assertEquals(Skill.TIME_MONEY, Skill.of(StepKind.PAY, hands.items[0], false))
    }

    @Test fun aPlateShowsAsManyDotsAsItSays() {
        for (n in 0..9) assertEquals(n, plateDots(n).toSet().size)
        for (g in ShapeGoal.values()) for (seed in 1..100) for (q in ShapeTasks.ask(g, Random(seed))) q.figure?.plates?.let { assertEquals("$g ${q.prompt}", it.each, plateDots(it.each).toSet().size) }
    }

    @Test fun shapeQuestionsHaveOneRightAnswer() {
        // Days, months and places are checked in QuizAndCalendarTest, planets and plants in AreaAndStagesTest.
        for (task in ShapeGoal.values().filter { it.step !in listOf(StepKind.CALENDAR, StepKind.WHERE, StepKind.STAGES) }) for (seed in 1..80) {
            val qs = ShapeTasks.ask(task, Random(seed)); assertEquals(3, qs.size)
            for (q in qs) {
                assertEquals(q.options.size, q.options.toSet().size); assertTrue(q.answerIndex in q.options.indices); val said = q.options[q.answerIndex]
                if (task !in listOf(ShapeGoal.CLUES, ShapeGoal.BIGGER, ShapeGoal.SIGNS, ShapeGoal.SIGN_SUM, ShapeGoal.SIGN_FIT)) assertNotNull(q.figure)
                assertEquals("three answers", if (task in listOf(ShapeGoal.FOLD, ShapeGoal.FAIR)) 2 else 3, q.options.size)
                val right = said.toIntOrNull()
                when (task) {
                    ShapeGoal.SIDES -> assertEquals(q.figure!!.shapes[0].size, right)
                    ShapeGoal.HIDDEN, ShapeGoal.SHARE -> q.figure!!.balance!!.let { b -> assertEquals(b.right, b.times * right!! + b.extra); assertEquals(1, q.options.count { b.times * it.toInt() + b.extra == b.right }) }
                    ShapeGoal.CLUES -> {
                        val (twice, both) = q.stimulus.lines().map { it.substringAfter("= ").toInt() }
                        assertEquals(both - twice / 2, right); assertTrue("${twice / 2}" in q.options); assertNotEquals(twice / 2, right)
                    }
                    ShapeGoal.STICKS -> q.figure!!.sticks!!.let { s -> val c = (0..3).map { s.count(s.from + it) }; assertEquals(c[3], right); assertEquals(c[1] - c[0], c[3] - c[2]) }
                    ShapeGoal.JOIN -> if (said == "a square") assertFalse("a square is a rectangle too", "a rectangle" in q.options)
                    ShapeGoal.FOLD -> assertEquals(listOf("Yes", "No"), q.options)
                    ShapeGoal.ROWS, ShapeGoal.CUT -> assertEquals(q.figure!!.area!!.total, right)
                    ShapeGoal.COVER, ShapeGoal.HALVES -> assertEquals(q.figure!!.patches.single().area, right)
                    ShapeGoal.COVER_MORE -> q.figure!!.patches.map { it.area }.let { (a, b) -> assertEquals(if (a > b) "The blue shape" else if (a < b) "The orange shape" else "They are the same", said) }
                    ShapeGoal.EDGE -> q.figure!!.patches.single().let { p -> assertEquals(p.edge, right); assertEquals(2 * (p.cols + p.rows), right); assertNotEquals(p.area, right); assertTrue("the area is the usual mistake", "${p.area}" in q.options) }
                    ShapeGoal.SQUARE -> q.figure!!.area!!.let { f ->
                        val (a, b) = f.cols; assertEquals(f.cols, f.rows); assertEquals("(a + b)² = a² + b² + 2ab", (a + b) * (a + b), a * a + b * b + 2 * a * b)
                        if ("whole big" in q.prompt) { assertEquals(f.total, right); assertTrue("a² + b² alone is the usual mistake", "${a * a + b * b}" in q.options) }
                        else if (right != null) assertEquals(f.total - a * a - b * b, right) else assertEquals("a×a + b×b + a×b + a×b", said)
                    }
                    ShapeGoal.RAMP -> q.figure!!.ramps.let { r ->
                        if (r.size == 2) assertEquals(if (r[0].up * r[1].along > r[1].up * r[0].along) "The blue ramp" else "The yellow ramp", said)
                        else assertEquals(Regex("after (\\d)").find(q.prompt)!!.groupValues[1].toInt() * r[0].up, right)
                    }
                    ShapeGoal.READ_TENS -> { assertEquals(q.figure!!.tens.single(), right); assertTrue("the number turned round", "${right!! % 10 * 10 + right / 10}" in q.options) }
                    ShapeGoal.TEN_MORE -> assertEquals(q.figure!!.tens.single() + if ("more" in q.prompt) 10 else -10, right)
                    ShapeGoal.BIGGER -> assertEquals(q.options.maxOf { it.toInt() }, right)
                    ShapeGoal.ADD_TENS, ShapeGoal.NEW_TEN, ShapeGoal.ADD_BOTH -> {
                        val (a, b) = q.figure!!.tens; assertEquals("$a + $b = ?", q.stimulus); assertEquals(a + b, right); assertTrue(right!! <= 100)
                        assertEquals("a new ten is made", task != ShapeGoal.ADD_TENS, a % 10 + b % 10 >= 10)
                    }
                    ShapeGoal.OPEN_TEN -> { val (a, b) = Regex("\\d+").findAll(q.stimulus).map { it.value.toInt() }.toList(); assertEquals(a - b, right); assertTrue("a ten is opened", b > a % 10); assertEquals(a, q.figure!!.tens.single()) }
                    ShapeGoal.PLATES -> q.figure!!.plates!!.let { assertEquals(it.count * it.each, right) }
                    ShapeGoal.SHARE_OUT -> q.figure!!.plates!!.let { assertEquals(it.loose, it.count * right!!); assertEquals(0, it.each) }
                    ShapeGoal.TIMES -> q.figure!!.plates!!.let { assertEquals("${it.count} × ${it.each}", said); assertEquals(List(it.count) { _ -> "${it.each}" }.joinToString(" + "), q.stimulus) }
                    ShapeGoal.SHADOW -> q.figure!!.shadows!!.let { s -> assertEquals("the same for both", s.tree * s.stick * s.times, right!! * (s.stick * s.times)); assertTrue(q.explanation.isNotEmpty()) }
                    ShapeGoal.ZERO -> {
                        val (a, b) = Regex("\\d+").findAll(q.stimulus).map { it.value.toInt() }.toList(); assertEquals(if ("+" in q.stimulus) a + b else a - b, right)
                        assertEquals(a, q.figure!!.plates!!.loose); assertTrue("zero is always offered", "0" in q.options)
                    }
                    ShapeGoal.SIGNS, ShapeGoal.SIGN_SUM -> {
                        val (l, r) = q.stimulus.split(" ? ").map { side -> side.split(" + ").sumOf { it.toInt() } }
                        assertEquals(if (l > r) '>' else if (l < r) '<' else '=', said[0]); assertTrue(q.praise.endsWith("${q.stimulus.replace("?", "${said[0]}")}."))
                        assertFalse("the voice does not tell", said.drop(2) in q.speak.substringBefore(". More")); assertEquals(3, qs.map { it.answerIndex }.toSet().size)
                    }
                    ShapeGoal.FAIR -> q.figure!!.cut!!.let { c -> assertEquals(if (c.shares.toSet().size == 1) "Yes" else "No", said); assertEquals(1f, c.shares.sum(), .001f); assertEquals(c.parts, c.shares.size) }
                    ShapeGoal.PART_NAME -> q.figure!!.cut!!.let { c -> assertTrue(c.fair); assertEquals(mapOf(2 to 1 to "one half", 4 to 1 to "one quarter", 4 to 3 to "three quarters")[c.parts to c.coloured], said) }
                    ShapeGoal.PART_OF -> q.figure!!.plates!!.let { assertEquals(it.loose, it.count * right!!); assertEquals(if ("half" in q.prompt) 2 else 4, it.count) }
                    ShapeGoal.WHOLE -> q.figure!!.plates!!.let { assertEquals(it.each * if ("half" in q.prompt) 2 else 4, right) }
                    ShapeGoal.DOUBLE -> { assertEquals(q.figure!!.tens.sum(), right); assertEquals(2 * q.prompt.filter { it.isDigit() }.toInt(), right) }
                    ShapeGoal.TURN -> q.options.map { o -> Regex("\\d+").findAll(o).fold(1) { n, m -> n * m.value.toInt() } }.let { n -> val all = q.figure!!.plates!!.let { it.count * it.each }; assertEquals("only one has as many", 1, n.count { it == all }); assertEquals(all, n[q.answerIndex]) }
                    ShapeGoal.LEFT_OVER -> q.figure!!.plates!!.let { assertEquals(it.loose % it.count, right) }
                    ShapeGoal.MISSING -> { val (a, c) = Regex("\\d+").findAll(q.stimulus).map { it.value.toInt() }.toList(); assertEquals(c - a, right); assertEquals(a, q.figure!!.plates!!.loose) }
                    ShapeGoal.SIGN_FIT -> { val n = q.stimulus.drop(4).toInt(); val fits = q.options.filter { if (q.stimulus[2] == '>') it.toInt() > n else it.toInt() < n }; assertEquals(listOf(said), fits); assertTrue(right!! > 0) }
                    else -> throw AssertionError("$task is not checked")
                }
            }
            if (task == ShapeGoal.FOLD) assertEquals("both answers are needed", 2, qs.map { it.answerIndex }.toSet().size)
        }
        assertEquals(listOf(3, 5, 7), (1..3).map { Sticks(3, true, 1).count(it) }); assertEquals(listOf(4, 7, 10), (1..3).map { Sticks(4, true, 1).count(it) })
    }

    @Test fun everyMirrorLineIsFolded() {
        for ((shape, line, fits) in ShapeTasks.FOLDS) {
            val (a, b) = line; val dx = b.x - a.x; val dy = b.y - a.y; val len = dx * dx + dy * dy
            val folded = shape.map { p -> val t = ((p.x - a.x) * dx + (p.y - a.y) * dy) / len; Pt(2 * (a.x + t * dx) - p.x, 2 * (a.y + t * dy) - p.y) }
            assertEquals("$shape $line", fits, folded.all { f -> shape.any { kotlin.math.abs(it.x - f.x) < .01f && kotlin.math.abs(it.y - f.y) < .01f } })
        }
    }

    @Test fun twoLettersThatMakeOneSound() {
        val teams = content.journey("letter_teams")!!; assertEquals(5, teams.items.size)
        for (i in teams.items) for (seed in 1L..60L) {
            val all = i.teams.flatMap { it.words }
            val h = LetterTeams.hear(i.teams, seed, Random(seed)); assertEquals("each team once", i.teams.map { it.letters }.toSet(), h.map { it.options[it.answerIndex] }.toSet())
            // A gap can turn a harmless word into a rude one.
            assertTrue(h.none { it.stimulus.substringAfter("\n") in listOf("f_k", "sh_t") })
            for (q in h) {
                val w = all.single { it.emoji == q.stimulus.substringBefore("\n") }
                assertEquals(w.word, q.stimulus.substringAfter("\n").replace("_", q.options[q.answerIndex])); assertFalse("the hint does not name the word", " ${w.word}" in q.hint)
            }
            val r = LetterTeams.read(i.teams, seed, Random(seed)); val words = LetterTeams.toRead(i.teams, seed)
            assertEquals(words.map { it.symbol }, r.map { it.stimulus }); assertTrue(r.size >= 2)
            r.zip(words).forEach { (q, w) -> assertEquals(w.emoji, q.options[q.answerIndex]); assertEquals(3, q.options.toSet().size); assertEquals(w.symbol, w.boxes.joinToString("")) }
            assertTrue("no word is said first and read later", words.none { w -> h.any { w.symbol in it.speak.split(" ", ".", "?") } || i.teams.any { it.example.word == w.symbol } })
        }
        assertEquals(listOf("c", "a", "t"), LearningItem("x", "cat", "", "🐱", emptyList(), 0).boxes)
        assertTrue(LetterTeams.problems("x", teams.items[1].teams, setOf("d")).any { "has not been taught" in it })
    }

    @Test fun aParentSeesTheLastLessonsQuestionByQuestion() {
        val k = StepKind.TRUTH; val i = content.journey("read_and_think")!!.items[0]
        val a = LessonAttempt("a", i.id, false, listOf(k), 7, 100).answer(k, Skill.NO_PICTURES, true, part = 0, helped = false)
            .answer(k, Skill.NO_PICTURES, true, part = 1, helped = true).answer(k, Skill.NO_PICTURES, false, Slip.ONE_WORD, 2, false).copy(done = true)
        val q = Truths.ask(i, Random(7L * 31 + k.ordinal)).map { "\"${it.options[it.answerIndex].dropLast(1)}\"" }
        val d = LessonDetail.of(content, listOf(a, a.copy(id = "b", done = false), a.copy(itemId = "gone"))).single()
        assertEquals(listOf("${q[0]}: right alone", "${q[1]}: right, with help", "${q[2]}: not yet. Takes one word for another"), d.lines)
        val w = content.journey("new_words_alone")!!.items[0]
        val b = a.copy(itemId = w.id, steps = listOf(StepKind.DECODE), answers = listOf(StepAnswer(StepKind.DECODE, null, true, part = 1)))
        assertEquals("${w.fresh[1].symbol}: right alone", LessonDetail.of(content, listOf(b)).single().lines.single())
        for (h in hands.items + content.journey("clock_and_coins")!!.items + content.journey("geometry")!!.items + content.journey("shape_algebra")!!.items + content.journey("tens_and_ones")!!.items + content.journey("same_groups")!!.items + content.journey("days_and_months")!!.items.filter { it.hands != null }) for (s in HandsOnTasks.steps(h.hands!!) - StepKind.DIFFER) {
            val line = LessonDetail.of(content, listOf(a.copy(itemId = h.id, steps = listOf(s), answers = listOf(StepAnswer(s, null, true, part = 2))))).single().lines.single()
            assertFalse("says what was asked", line.startsWith(s.label)); assertTrue(line.endsWith(": right alone"))
        }
        assertEquals(3, LessonDetail.of(content, List(5) { a.copy(id = "$it", updatedMs = it.toLong()) }).size)
    }

    // ---- experiments and sentences without pictures ----
    private val tries = content.journey("try_and_see")!!
    private val truths = content.journey("read_and_think")!!

    @Test fun anExperimentIsGuessedWatchedAndExplained() {
        assertEquals(9, tries.items.size)
        for (i in tries.items) {
            val e = i.experiment!!
            assertEquals(listOf(StepKind.MEET) + Experiments.steps, QuestionFactory.lessonSteps(tries, i))
            for (seed in 1..20) for (k in Experiments.steps) {
                val q = QuestionFactory.forStep(k, i, tries.items, Random(seed))!!
                assertEquals(3, q.options.toSet().size); assertTrue(q.options.all { it in q.speak })
                assertEquals(when (k) { StepKind.EXPLAIN -> e.explain.right; StepKind.APPLY -> e.apply.right; else -> e.guess.right }, q.options[q.answerIndex])
                assertEquals("the right answer has no reason against it", "", q.why[q.answerIndex])
                if (k == StepKind.EXPLAIN || k == StepKind.APPLY) assertEquals(2, q.why.count { it.isNotEmpty() })
                assertFalse("the hint does not name the answer", q.options[q.answerIndex].lowercase() in q.hint.lowercase())
            }
            assertTrue("a wrong guess is welcome", "new" in Experiments.afterGuess(e, e.guess.wrong[0])); assertEquals("", Experiments.afterGuess(e, ""))
        }
        assertNull("a guess is not marked", Skill.of(StepKind.PREDICT, tries.items[0], false)); assertEquals(Skill.EXPERIMENTS, Skill.of(StepKind.EXPLAIN, tries.items[0], false))
    }

    @Test fun aGuessIsKeptWhenTheAppCloses() {
        val s = Store(); val a = LessonAttempts(s).open("ann", "try:float", false, Experiments.steps)
        LessonAttempts(s).save("ann", a.copy(guess = "They both sink").next())
        val b = LessonAttempts(s).open("ann", "try:float", false, Experiments.steps)
        assertEquals("They both sink", b.guess); assertEquals(1, b.step); assertTrue(b.answers.isEmpty())
    }

    @Test fun trueSentencesTakeReadingAndNoPictures() {
        val seen = truths.items.flatMap { it.truths }.flatMap { it.wrong + it.right }
        assertEquals("no sentence is used twice", seen.size, seen.toSet().size)
        val elsewhere = content.journeys.flatMap { it.items }.flatMap { listOf(it.symbol) + it.story?.lines.orEmpty() }.toSet()
        assertTrue(seen.none { it in elsewhere })
        for (i in truths.items) for (seed in 1..20) {
            val q = Truths.ask(i, Random(seed)); assertEquals(Truths.ASKED, q.toSet().size)
            for (x in q) {
                assertTrue(i.truths.any { it.right == x.options[x.answerIndex] }); assertEquals("nothing gives it away", "", x.stimulus + x.speak)
                assertTrue("only letters", x.options.all { o -> o.all { it.isLetter() || it in " ." } })
            }
        }
        assertEquals(setOf(0, 1, 2), (1..40).map { Truths.ask(truths.items[0], Random(it))[0].answerIndex }.toSet())
    }

    @Test fun aBrokenExperimentOrSentenceIsFound() {
        val e = tries.items[0].experiment!!
        assertTrue(Experiments.problems("x", e.copy(moments = listOf("Look.", "${e.guess.right}."))).any { "before the child is asked" in it })
        assertTrue(Experiments.problems("x", e.copy(actors = e.actors.map { it.copy(at = List(2) { _ -> it.at[0] }) })).any { "nothing happens" in it })
        assertTrue(Experiments.problems("x", e.copy(explain = e.explain.copy(whyNot = emptyList()))).any { "a reason for each" in it })
        assertTrue(Truths.problems("x", List(3) { Truth("A cat can run.", listOf("A yak can run.", "A hat can run.")) }, setOf("a", "cat", "hat", "can", "run")).any { "\"yak\"" in it })
    }

    @Test fun aTextHasToBeReadToFindWhatIsTrue() {
        val find = content.journey("read_and_find_out")!!; assertEquals(20, find.items.sumOf { it.truths.size })
        for (i in find.items) for (t in i.truths) { assertTrue(t.text.isNotEmpty()); assertFalse(t.right in t.text) }
        val q = Truths.ask(find.items[0], Random(1)); assertTrue(q.all { x -> x.stimulus.isNotEmpty() && x.prompt == Truths.FIND_OUT })
        assertTrue(Truths.problems("x", List(3) { Truth("A cat can run.", listOf("A hat can run.", "A can run."), "A cat can run.") }, setOf("a", "cat", "hat", "can", "run")).any { "the same words" in it })
        assertEquals("a card of its own", 1, content.journeys.count { "Read and find out" in it.title + it.blurb })
    }

    @Test fun aWrongSentenceSaysWhatWasMissed() {
        fun s(a: String, b: String) = Slip.ofSentence(a, b)
        assertEquals(Slip.LOST_NOT, s("A cat is not a dog.", "A cat is a dog.")); assertEquals(Slip.WORD_ORDER, s("A dog can nap on a bed.", "A bed can nap on a dog."))
        assertEquals(Slip.ONE_WORD, s("The ant is a bug.", "The ant is a bus.")); assertNull(s("A cat is not a dog.", "A cat is a bat.")); assertNull(s("A cat.", "A cat."))
    }

    @Test fun eachSentenceIsCountedWithItsOwnHelp() {
        val s = Store(); val k = StepKind.TRUTH; val steps = listOf(k)
        var a = LessonAttempts(s).open("ann", "truth:is", false, steps)
        a = a.answer(k, Skill.NO_PICTURES, true, part = 0, helped = false).hint(k).answer(k, Skill.NO_PICTURES, true, part = 1, helped = true)
            .answer(k, Skill.NO_PICTURES, false, Slip.LOST_NOT, 2, true).answer(k, Skill.NO_PICTURES, true, part = 2)
        LessonAttempts(s).save("ann", a); val b = LessonAttempts(s).all("ann").single()
        assertEquals(a.answers, b.answers); assertEquals("the first pick counts", listOf(true, true, false), b.answers.map { it.correct })
        val r = MasteryTracker(s).apply("ann", b.outcome())
        assertEquals("1 alone, 1 with a hint, 1 not yet", LessonSummary.of(content, mapOf(r.itemId to r), 0).skills.single().how)
        assertEquals(1, r.mistakes[Slip.LOST_NOT.name])
    }

    @Test fun homeActivitiesFitTheKindOfMistakeAndAreFollowedUp() {
        fun r(all: Int, right: Int, helped: Int = 0, slips: Int = 2) = rec("truth:is", Mastery.PRACTISING, 5, 5)
            .copy(mistakes = mapOf("LOST_NOT" to slips), skills = mapOf(Skill.NO_PICTURES to SkillRecord(all, right, 0, 0, Mastery.PRACTISING, helped)))
        fun of(x: ItemRecord, t: HomeBook.Tick? = null) = HomeActivities.of(content, mapOf(x.itemId to x), ticks = t?.let { mapOf(Skill.NO_PICTURES to it) } ?: emptyMap())
        assertEquals("The not game", of(r(5, 3)).single().title); assertTrue("(2 times)" in of(r(5, 3)).single().because)
        assertEquals("once is no pattern", "True or silly?", of(r(5, 3, slips = 1)).single().title)
        val tick = HomeBook.Tick(0, 5, 3)
        assertEquals("", of(r(5, 3), tick).single().since); assertEquals("Since you did this: 1 of 3 right alone.", of(r(8, 5, helped = 1), tick).single().since)
        assertTrue("it goes well alone now", of(r(10, 7), tick).isEmpty())
        val s = Store(); val b = HomeBook(s); b.tick("ann", Skill.LETTERS, true)
        assertEquals(0, b.ticks("ann").getValue(Skill.LETTERS).attempts)
    }

    @Test fun aHardExperimentIsDoneAtHome() {
        val r = rec("try:push", Mastery.PRACTISING, 5, 5).copy(skills = mapOf(Skill.EXPERIMENTS to SkillRecord(4, 1, 0, 0, Mastery.PRACTISING)))
        assertEquals(tries.items.single { it.id == "try:push" }.experiment!!.home, HomeActivities.of(content, mapOf(r.itemId to r)).single().how)
    }

    @Test fun aTickLastsAWeekAndIsKeptPerChild() {
        val s = Store(); var t = 100 * day; val b = HomeBook(s) { t }
        b.tick("ann", Skill.LETTERS, true); assertEquals(setOf(Skill.LETTERS), b.done("ann")); assertTrue(b.done("ben").isEmpty())
        t += 7 * day; assertTrue(b.done("ann").isEmpty()); t = 100 * day
        b.tick("ann", Skill.LETTERS, false); assertTrue(b.done("ann").isEmpty())
        s.putString("home_done_v2_ann", "{{ broken"); assertTrue(b.done("ann").isEmpty()); b.forget("ann"); assertNull(s.getString("home_done_v2_ann"))
    }

    // ---- read-along ----
    @Test fun aSpokenPlaceAndATapFindTheirWord() {
        val l = "The hen is on the bus!"
        assertEquals(listOf("the", "hen", "is", "on", "the", "bus"), ReadAlong.words(l).indices.map { ReadAlong.word(l, it) })
        assertEquals(1, ReadAlong.at(l, 5)); assertEquals("a gap is no word", -1, ReadAlong.at(l, 3)); assertEquals(-1, ReadAlong.at(l, 21))
        assertEquals("some voices count the space", 1, ReadAlong.spoken(l, 3)); assertEquals(5, ReadAlong.spoken(l, 18)); assertEquals(-1, ReadAlong.spoken(l, 21))
        assertEquals("", ReadAlong.word(l, 9)); assertTrue(ReadAlong.words("").isEmpty())
        val hen = content.sounds["hen"]
        assertEquals(listOf(Say.Sound("h"), Say.Sound("e"), Say.Sound("n"), Say.Words("hen")), ReadAlong.script("hen", hen) { true })
        assertEquals("no half sounded words", listOf(Say.Words("hen")), ReadAlong.script("hen", hen) { false })
        assertEquals(listOf(Say.Words("the")), ReadAlong.script("the", null) { true })
    }

    // ---- today's plan ----
    private val day = MasteryTracker.DAY_MS
    private fun rec(id: String, level: Mastery, seen: Long, due: Long) = ItemRecord(id, level, 1, 5, 5, 0, seen, due, 0, emptyMap())
    private fun parts(records: List<ItemRecord>, now: Long = 100, starts: Map<String, String> = emptyMap()) = DayPlans.choose(content, records.associateBy { it.itemId }, now, starts)

    @Test fun aDayIsRememberNewAndGame() {
        val first = parts(emptyList())
        assertEquals(listOf(DayStep.Part.NEW, DayStep.Part.NEW, DayStep.Part.GAME), first.map { it.first })
        assertEquals(listOf("letter:A", "letter:B", "listen:rhyme-1"), first.map { it.second.item.id })
        val later = parts(listOf(rec("letter:A", Mastery.PRACTISING, 5, 50), rec("letter:B", Mastery.PRACTISING, 6, 500)))
        assertEquals(DayStep.Part.values().toList(), later.map { it.first })
        assertEquals(listOf("letter:A", "letter:C", "listen:rhyme-1"), later.map { it.second.item.id }); assertTrue(later[0].second.revision)
        val none = parts(listOf(rec("letter:A", Mastery.MASTERED, 5, 500), rec("letter:B", Mastery.PRACTISING, 6, 500)))
        assertEquals("nothing due: the weakest", "letter:B", none[0].second.item.id)
    }

    @Test fun gamesWaitUntilTheChildIsReadyAndTakeTurns() {
        val games = DayPlans.GAMES.map { content.journey(it)!! }
        val played = games[0].items.mapIndexed { n, i -> rec(i.id, Mastery.MASTERED, 50L + n, 9999) } + rec("letter:A", Mastery.PRACTISING, 5, 9999)   // the weakest, so it is what is remembered
        assertEquals("the one played longest ago", games[0].items[0].id, parts(played).last().second.item.id)
        assertEquals("word_changes", parts(played + games[1].items.map { rec(it.id, Mastery.MASTERED, 60, 9999) } + rec("word:man", Mastery.PRACTISING, 5, 9999)).last().second.journey.id)
        assertEquals("the check went past it", "more_listening", parts(played, starts = mapOf("reading" to "more_words")).last().second.journey.id)
        assertEquals("never the same lesson twice", 3, parts(listOf(rec(games[0].items[0].id, Mastery.PRACTISING, 5, 50))).map { it.second.item.id }.toSet().size)
    }

    @Test fun thePlanStaysTheSameAllDayAndEnds() {
        val s = Store(); var t = 10 * day + 1000
        val plans = DayPlans(s, { t }, { 0L })
        val a = plans.today(content, "ann")
        assertTrue(a.none { it.done }); t += 1000
        MasteryTracker(s, { t }).apply("ann", LessonOutcome(a[0].pick.item.id, listOf(false, true), 0, true)); t += 1000
        val b = plans.today(content, "ann")
        assertEquals(a.map { it.pick.item.id }, b.map { it.pick.item.id }); assertEquals("a mistake still finishes it", listOf(true, false, false), b.map { it.done })
        a.drop(1).forEach { MasteryTracker(s, { t }).apply("ann", LessonOutcome(it.pick.item.id, listOf(true), 0, true)) }
        assertTrue(plans.today(content, "ann").all { it.done })
        t += day
        val c = plans.today(content, "ann")
        assertEquals(DayStep.Part.REMEMBER, c[0].part); assertTrue(c.none { it.done })
        assertNotEquals("each child has their own", c.map { it.pick.item.id }, plans.today(content, "ben").map { it.pick.item.id })
    }

    @Test fun aNewStartingPlaceChangesAPlanNotBegunAndADamagedOneIsMadeAgain() {
        val s = Store(); var t = 10 * day + 1000
        val plans = DayPlans(s, { t }, { 0L })
        plans.today(content, "ann")
        Placement(s).save("ann", "reading", "blend_and_read")
        val moved = plans.today(content, "ann")
        assertEquals("word:cat", moved[0].pick.item.id); t += 1000
        MasteryTracker(s, { t }).apply("ann", LessonOutcome("word:cat", listOf(true), 0, true))
        Placement(s).save("ann", "reading", "more_words")
        assertEquals("begun, so it stays", moved.map { it.pick.item.id }, plans.today(content, "ann").map { it.pick.item.id })
        s.putString("day_plan_v1_ann", "{{ broken"); assertEquals(3, plans.today(content, "ann").size)
        plans.forget("ann"); assertNull(s.getString("day_plan_v1_ann"))
    }
}
