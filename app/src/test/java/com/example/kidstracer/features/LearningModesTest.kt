package com.example.kidstracer.features

import com.example.kidstracer.features.abacus.Abacus
import com.example.kidstracer.features.abacus.AbacusChallenge
import com.example.kidstracer.features.abacus.AbacusKind
import com.example.kidstracer.features.abacus.ChallengeKind
import com.example.kidstracer.features.arithmetic.Level
import com.example.kidstracer.features.arithmetic.Op
import com.example.kidstracer.features.arithmetic.Question
import com.example.kidstracer.features.arithmetic.QuestionGenerator
import com.example.kidstracer.features.arithmetic.QuizConfig
import com.example.kidstracer.features.arithmetic.QuizSession
import com.example.kidstracer.features.arithmetic.SpokenQuestion
import com.example.kidstracer.features.arithmetic.Verdict
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.ProgressSummarizer
import com.example.kidstracer.features.progress.Record
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

private class MemStore : KeyValueStore {
    val m = HashMap<String, Any>()
    override fun getString(key: String) = m[key] as String?
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getInt(key: String, default: Int) = (m[key] as Int?) ?: default
    override fun putInt(key: String, value: Int) { m[key] = value }
    override fun getLong(key: String, default: Long) = (m[key] as Long?) ?: default
    override fun putLong(key: String, value: Long) { m[key] = value }
    override fun remove(key: String) { m.remove(key) }
}

class LearningModesTest {

    // ---------------- arithmetic ----------------

    @Test fun everyGeneratedQuestionIsWholeAndNonNegative() {
        val gen = QuestionGenerator(Random(1))
        for (level in Level.values()) {
            var prev: Question? = null
            repeat(2000) {
                val q = gen.next(Op.values().toSet(), level, prev)
                assertTrue("negative: ${q.text}", q.answer >= 0)
                if (q.op == Op.DIV) {
                    assertTrue(q.b != 0)
                    assertEquals("not exact: ${q.text}", 0, q.a % q.b)
                }
                if (q.op == Op.SUB) assertTrue(q.a >= q.b)
                assertTrue(q != prev)
                prev = q
            }
        }
    }

    @Test fun levelsKeepNumbersSmall() {
        val gen = QuestionGenerator(Random(2))
        repeat(500) {
            val q = gen.next(setOf(Op.ADD, Op.SUB), Level.L1)
            assertTrue(q.a <= 10 && q.b <= 10 && q.answer in 0..10)
        }
        repeat(500) { assertTrue(gen.next(setOf(Op.MUL), Level.L3).answer <= 100) }
    }

    @Test fun answersMatchPlainArithmetic() {
        assertEquals(7, Question(3, Op.ADD, 4).answer)
        assertEquals(2, Question(5, Op.SUB, 3).answer)
        assertEquals(42, Question(6, Op.MUL, 7).answer)
        assertEquals(6, Question(42, Op.DIV, 7).answer)
    }

    @Test fun aQuizGoesOnWhereItWasAfterThePhoneClosedTheApp() {
        val q = QuizSession(QuizConfig(setOf(Op.ADD, Op.MUL), Level.L2, 3)); q.submit(q.current.answer); q.submit(-1)
        val back = QuizSession.of(q.save())!!
        assertEquals(q.current, back.current); assertEquals(1, back.index); assertEquals(q.config, back.config)
        assertEquals("the second wrong try counts as the second", Verdict.REVEALED, back.submit(-1)); back.submit(back.current.answer)
        assertTrue(back.finished); assertEquals(2, back.correctCount); assertEquals(3, back.scores().sumOf { it.total })
        assertEquals(null, QuizSession.of(back.save())); assertEquals(null, QuizSession.of(null)); assertEquals(null, QuizSession.of(intArrayOf(1, 2)))
    }

    @Test fun sessionScoringTwoTries() {
        val s = QuizSession(QuizConfig(setOf(Op.ADD), Level.L1, questions = 3), QuestionGenerator(Random(3)))
        // Q1 right first time
        assertEquals(Verdict.CORRECT, s.submit(s.current.answer))
        // Q2 wrong then right: finishes the question but not counted as first-time correct
        assertEquals(Verdict.TRY_AGAIN, s.submit(s.current.answer + 1))
        assertEquals(Verdict.CORRECT, s.submit(s.current.answer))
        // Q3 wrong twice: answer is revealed
        assertEquals(Verdict.TRY_AGAIN, s.submit(null))
        assertEquals(Verdict.REVEALED, s.submit(s.current.answer + 5))
        assertTrue(s.finished)
        val sc = s.scores().single()
        assertEquals(Op.ADD, sc.op); assertEquals(1, sc.correct); assertEquals(3, sc.total)
        assertEquals(1, s.stars())
    }

    @Test fun skipCountsAsWrongAndPerfectGetsThreeStars() {
        val s = QuizSession(QuizConfig(setOf(Op.MUL, Op.DIV), Level.L2, questions = 4), QuestionGenerator(Random(4)))
        s.skip()
        repeat(3) { s.submit(s.current.answer) }
        assertTrue(s.finished)
        assertEquals(3, s.scores().sumOf { it.correct })
        assertEquals(4, s.scores().sumOf { it.total })
        val p = QuizSession(QuizConfig(setOf(Op.ADD), Level.L1, questions = 5), QuestionGenerator(Random(5)))
        repeat(5) { p.submit(p.current.answer) }
        assertEquals(3, p.stars())
    }

    @Test fun spokenQuestionsUseWordsForSmallNumbers() {
        assertEquals("What is seven minus three?", SpokenQuestion.english(Question(7, Op.SUB, 3)))
        assertEquals("What is 12 divided by four?", SpokenQuestion.english(Question(12, Op.DIV, 4)))
        assertTrue(SpokenQuestion.kannada(Question(7, Op.SUB, 3)).startsWith("ಏಳು ಮೈನಸ್ ಮೂರು"))
        assertTrue(SpokenQuestion.kannada(Question(40, Op.MUL, 2)).contains("40"))
    }

    // ---------------- abacus ----------------

    @Test fun countingFrameTapsSlideBeads() {
        val a = Abacus(AbacusKind.COUNTING_FRAME, 2)
        // ones rod = rod 1. Tap the right-most bead (position 9): 1 counted.
        a.tapFrameBead(1, 9); assertEquals(1, a.value)
        a.tapFrameBead(1, 5); assertEquals(5, a.value)      // slides beads 5..9 across
        a.tapFrameBead(1, 5); assertEquals(4, a.value)      // tapping the left-most counted bead undoes one
        a.tapFrameBead(0, 7); assertEquals(34, a.value)     // tens rod: 3 beads = 30
        a.tapFrameBead(1, 0); assertEquals(40, a.value)     // 10 ones beads = 10, shown as 40 in total
    }

    @Test fun sorobanBeadsAndHeaven() {
        val a = Abacus(AbacusKind.SOROBAN, 2)
        a.tapHeaven(1); assertEquals(5, a.value)
        a.tapEarthBead(1, 1); assertEquals(7, a.value)      // two earth beads
        a.tapEarthBead(1, 0); assertEquals(5, a.value)      // tap first counted bead releases all
        a.tapHeaven(0); a.tapEarthBead(0, 3); assertEquals(95, a.value)
        a.tapHeaven(1); assertEquals(90, a.value)
    }

    @Test fun setValueRoundTripsForBothKinds() {
        for (kind in AbacusKind.values()) {
            val a = Abacus(kind, 3)
            for (n in listOf(0, 1, 4, 5, 9, 10, 47, 99, 100, 586, 999)) {
                a.setValue(n); assertEquals("$kind $n", n, a.value)
            }
        }
    }

    @Test fun setValueRejectsTooBig() {
        try { Abacus(AbacusKind.SOROBAN, 2).setValue(100); assertTrue(false) } catch (e: IllegalArgumentException) { }
    }

    @Test fun challengesCheckCorrectly() {
        val a = Abacus(AbacusKind.COUNTING_FRAME, 2)
        val make = AbacusChallenge(ChallengeKind.MAKE, 23)
        assertFalse(make.isMade(a))
        a.setValue(23); assertTrue(make.isMade(a))
        val read = AbacusChallenge(ChallengeKind.READ, 47)
        assertTrue(read.isReadCorrect(47)); assertFalse(read.isReadCorrect(null)); assertFalse(read.isReadCorrect(7))
        repeat(100) { assertTrue(AbacusChallenge.random(ChallengeKind.MAKE, 20).target in 1..20) }
    }

    // ---------------- progress ----------------

    private fun repo(t: LongArray = longArrayOf(1_000_000)): ProgressRepository {
        var n = 0
        return ProgressRepository(MemStore(), now = { t[0] }, newId = { "id${n++}" })
    }

    @Test fun firstRunCreatesADefaultStudent() {
        val r = repo()
        assertEquals("Student 1", r.current().name)
        assertEquals(1, r.students().size)
    }

    @Test fun studentsAddSelectAndDelete() {
        val r = repo()
        val a = r.addStudent("Punarvi")!!
        assertEquals(a.id, r.current().id)
        assertNull(r.addStudent("punarvi")); assertNull(r.addStudent("  "))
        r.record(Activity.QUIZ, "ADD", 4, 5)
        val first = r.students().first()
        r.select(first.id); r.record(Activity.QUIZ, "SUB", 1, 5)
        assertEquals(1, r.records(first.id).size)
        assertTrue(r.deleteStudent(a.id))
        assertEquals(1, r.students().size)
        assertEquals(1, r.records().size)           // deleted student's records are gone
        assertFalse(r.deleteStudent("nobody"))
        assertTrue(r.deleteStudent(first.id))       // the last one can go too
        assertEquals(1, r.students().size); assertFalse(r.current().id == first.id); assertTrue(r.records().isEmpty())
    }

    @Test fun recordsCapAndSurviveBadJson() {
        // Nearly full from the start: filling it one by one rewrites the whole list thousands of times.
        val full = List(ProgressRepository.MAX_RECORDS - 5) { Record(it.toLong(), "id0", Activity.TRACE, "A", 1, 1) }
        val store = MemStore().apply { putString("records_v1", ProgressRepository.encodeRecords(full)) }
        val r = ProgressRepository(store, now = { 1_000_000 }, newId = { "id0" })
        assertEquals(full.size, r.records().size)
        repeat(15) { r.record(Activity.TRACE, "A", 1, 1) }
        assertEquals(ProgressRepository.MAX_RECORDS, r.records().size)
        assertEquals("the oldest go first", 10L, r.records().first().timestampMs)
        assertTrue(ProgressRepository.decodeRecords("garbage").isEmpty())
        assertTrue(ProgressRepository.decodeStudents(null).isEmpty())
        r.record(Activity.QUIZ, "ADD", 9, 5) // correct is clamped to total
        assertEquals(5, r.records().last().correct)
    }

    @Test fun summaryTotalsStreakAndAdvice() {
        val day = 24L * 3600 * 1000
        val now = 10 * day + 5000
        fun rec(daysAgo: Int, a: Activity, k: String, c: Int, n: Int) = Record(now - daysAgo * day, "s", a, k, c, n)
        val recs = listOf(
            rec(0, Activity.TRACE, "A", 1, 1), rec(0, Activity.TRACE, "A", 1, 1), rec(1, Activity.TRACE, "B", 1, 1),
            rec(0, Activity.QUIZ, "ADD", 9, 10), rec(1, Activity.QUIZ, "MUL", 2, 8), rec(2, Activity.QUIZ, "DIV", 1, 2),
            rec(2, Activity.ABACUS, "MAKE", 3, 4), rec(5, Activity.TRACE, "A", 1, 1),
        )
        val s = ProgressSummarizer.summarize(recs, now)
        assertEquals(8, s.totalSessions)
        assertEquals("A" to 3, s.traced.first())
        assertEquals(90, s.quizByOp.getValue("ADD").percent)
        assertEquals(listOf("MUL"), s.needsPractice)          // DIV has too few questions to judge
        assertEquals(75, s.abacus.percent)
        assertEquals(3, s.streakDays)                          // today, 1 and 2 days ago
        assertEquals(7, s.last7Days.size)
        assertEquals(3, s.last7Days.last())                    // 3 records today
        assertEquals(now, s.lastActiveMs)
    }

    @Test fun streakSurvivesBeforeTodaysFirstSession() {
        val day = 24L * 3600 * 1000
        val now = 10 * day + 1000
        val recs = listOf(Record(now - day, "s", Activity.TRACE, "A", 1, 1), Record(now - 2 * day, "s", Activity.TRACE, "A", 1, 1))
        assertEquals(2, ProgressSummarizer.summarize(recs, now).streakDays)
        assertEquals(0, ProgressSummarizer.summarize(emptyList(), now).streakDays)
        assertNotNull(ProgressSummarizer.summarize(emptyList(), now))
    }

    @Test fun timeZoneMovesTheDayBoundary() {
        val day = 24L * 3600 * 1000
        val ist = (5.5 * 3600 * 1000).toInt()
        // 20:00 UTC is already the next day in India
        val t = 5 * day + 20L * 3600 * 1000
        val s = ProgressSummarizer.summarize(listOf(Record(t, "s", Activity.TRACE, "A", 1, 1)), t + 1000) { ist }
        assertEquals(1, s.last7Days.last())
    }
}
