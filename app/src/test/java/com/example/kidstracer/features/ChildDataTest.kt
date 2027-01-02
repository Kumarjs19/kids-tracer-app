package com.example.kidstracer.features

import com.example.kidstracer.features.accounts.ChildData
import com.example.kidstracer.features.accounts.Removal
import com.example.kidstracer.features.accounts.Removals
import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.arithmetic.HeardStatus
import com.example.kidstracer.features.arithmetic.VoiceAttempt
import com.example.kidstracer.features.arithmetic.VoiceAttemptLog
import com.example.kidstracer.features.learning.Content
import com.example.kidstracer.features.learning.LessonAttempts
import com.example.kidstracer.features.learning.StepKind
import com.example.kidstracer.features.learning.LessonOutcome
import com.example.kidstracer.features.learning.LessonSummary
import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.learning.CheckQuestion
import com.example.kidstracer.features.learning.CheckUpBook
import com.example.kidstracer.features.learning.DayPlans
import com.example.kidstracer.features.learning.GrowthBook
import com.example.kidstracer.features.learning.HomeBook
import com.example.kidstracer.features.learning.ReadingAnswer
import com.example.kidstracer.features.learning.ReadingAsk
import com.example.kidstracer.features.learning.KannadaBook
import com.example.kidstracer.features.learning.KnMark
import com.example.kidstracer.features.learning.ShelfBook
import com.example.kidstracer.features.learning.LadderBook
import com.example.kidstracer.features.learning.Comeback
import com.example.kidstracer.features.learning.SentenceBook
import com.example.kidstracer.features.learning.SentencePlace
import com.example.kidstracer.features.learning.LadderPlace
import com.example.kidstracer.features.learning.Reach
import com.example.kidstracer.features.learning.WordMark
import com.example.kidstracer.features.learning.PlanBook
import com.example.kidstracer.features.learning.StudyPlan
import com.example.kidstracer.features.learning.Grade
import com.example.kidstracer.features.learning.ColourBook
import com.example.kidstracer.features.learning.Colouring
import com.example.kidstracer.features.learning.Crayon
import com.example.kidstracer.features.learning.CraftBook
import com.example.kidstracer.features.learning.CraftPhotos
import com.example.kidstracer.features.learning.ShelfPlace
import com.example.kidstracer.features.learning.Placement
import com.example.kidstracer.features.learning.Question
import com.example.kidstracer.features.learning.Skill
import com.example.kidstracer.features.learning.RewardBook
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressReport
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.ProgressSummarizer
import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.worksheet.engine.TracePosition
import com.example.kidstracer.features.worksheet.engine.WritingBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private class ChildStore : KeyValueStore {
    val m = mutableMapOf<String, Any>()
    override fun getString(key: String) = m[key] as String?
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getInt(key: String, default: Int) = (m[key] as Int?) ?: default
    override fun putInt(key: String, value: Int) { m[key] = value }
    override fun getLong(key: String, default: Long) = (m[key] as Long?) ?: default
    override fun putLong(key: String, value: Long) { m[key] = value }
    override fun remove(key: String) { m.remove(key) }
}

class ChildDataTest {
    private val store = ChildStore()
    private val repo = ProgressRepository(store)
    private val spec = AssignmentSpec(title = "A-Z", input = "A-Z")
    private val folder = java.nio.file.Files.createTempDirectory("crafts").toFile()
    private val removals = Removals(java.io.File(folder, "removing"))
    private val photos = CraftPhotos(folder)
    @org.junit.After fun tidy() { folder.deleteRecursively() }

    /** Leaves something in every per-child place. */
    private fun fill(id: String) {
        repo.record(Activity.LESSON, "letter:A", 2, 3, id)
        MasteryTracker(store).apply(id, LessonOutcome("letter:A", listOf(true, true, false), 1, true))
        RewardBook(store).lessonFinished(id, "letter:A", "attempt-1")
        Placement(store).save(id, "maths", "number_bonds")
        HomeBook(store).tick(id, Skill.LETTERS, true)
        DayPlans(store).today(Content.parse(listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map(::File).first { it.exists() }.readText()), id)
        ShelfBook(store).save(id, ShelfPlace(2, true, mapOf("shelf:nut" to 5L), listOf(ReadingAnswer(ReadingAsk.FIND, true, 5L))))
        KannadaBook(store).save(id, mapOf("kn:vowels-1:ಅ" to KnMark(2, 9L, 1)))
        LadderBook(store).save(id, LadderPlace(2, true, Reach.HARD, mapOf("log" to WordMark(false, 5L))))
        SentenceBook(store).save(id, SentencePlace(2, mapOf("The dog is wet." to true), mapOf("The dog is wet." to Comeback(9, 1))))
        PlanBook(store).save(id, StudyPlan("Grade 1", Grade.ONE.journeys))
        ColourBook(store).save(id, Colouring.PICTURES[0], List(Colouring.PICTURES[0].regions.size) { Crayon.BLUE })
        CraftBook(store).made(id, "puppet", true, 5L)
        photos.file(id, "puppet").apply { parentFile!!.mkdirs() }.writeText("photo")
        CheckUpBook(store).finish(id, listOf(CheckQuestion(Skill.READING, "letter:A", Question(StepKind.READ, "", "", listOf("a", "b"), 0, "", ""))), listOf(false))
        GrowthBook(store).add(id, 0, listOf(9, 3, 1, 12, 4), 2)
        LessonAttempts(store).open(id, "letter:A", false, listOf(StepKind.MEET, StepKind.FIND))
        WritingBook(store).run { finish(id, "words:cat sun hen"); add(id, 'a', 90, 0); keepInk(id, "alone:cat", listOf(SketchStroke(listOf(Pt(1f, 2f), Pt(3f, 4f)), 1L, 2f))) }
        SavedWork(store).savePaper(id, spec, listOf(listOf(SketchStroke(listOf(Pt(1f, 2f), Pt(3f, 4f)), 1L, 2f))))
        SavedWork(store).savePosition(id, spec, TracePosition(0, 1, 0))
        val a = ClassRepository(store).assign(spec, "", listOf(id), "")!!
        ClassRepository(store).submit(a.id, id, emptyList())
    }

    private fun mentions(id: String) = store.m.filter { (k, v) -> id in k || id in v.toString() }.keys

    @Test fun deletingAChildLeavesNothingBehindAndTouchesNobodyElse() {
        val stays = repo.current().id
        val goes = repo.addStudent("Asha")!!.id
        fill(stays); fill(goes)
        val before = mentions(stays)
        assertEquals(Removal.DONE, ChildData(store, photos, removals).delete(goes))
        assertEquals("still stored about the deleted child", emptySet<String>(), mentions(goes))
        assertFalse(photos.file(goes, "puppet").exists()); assertFalse(photos.file(goes, "puppet").parentFile!!.exists()); assertTrue(photos.file(stays, "puppet").exists())
        assertEquals("the remaining child is now the one practising", before + "current_student", mentions(stays))
        assertEquals(1, MasteryTracker(store).all(stays).size)
        assertEquals(1, RewardBook(store).stickers(stays).size)
        assertEquals(1, SavedWork(store).list(stays).size)
    }

    @Test fun theOnlyChildCanBeDeletedAndAnEmptyProfileTakesTheirPlace() {
        val id = repo.current().id
        fill(id)
        VoiceAttemptLog(store).apply { enabled = true }.add(VoiceAttempt(1L, "d", "en-IN", "2 + 2", 4, "four", "four", 4, HeardStatus.MATCH, 1L, null))
        assertEquals(Removal.DONE, ChildData(store, photos, removals).delete(id))
        assertEquals("still stored about the deleted child", emptySet<String>(), mentions(id))
        assertEquals("what they said is gone too", 0, VoiceAttemptLog(store).count())
        assertEquals(1, repo.students().size)
        val fresh = repo.current().id
        assertTrue(repo.records(fresh).isEmpty()); assertTrue(MasteryTracker(store).all(fresh).isEmpty())
        assertEquals(Removal.NO_CHILD, ChildData(store, photos, removals).delete("nobody"))
    }

    @Test fun clearingHistoryKeepsStickersAndSavedWork() {
        val id = repo.current().id
        fill(id)
        assertEquals(ShelfPlace(2, true, mapOf("shelf:nut" to 5L), listOf(ReadingAnswer(ReadingAsk.FIND, true, 5L))), ShelfBook(store).of(id))
        assertEquals(mapOf("kn:vowels-1:ಅ" to KnMark(2, 9L, 1)), KannadaBook(store).of(id))
        ChildData(store, photos, removals).clearHistory(id)
        assertTrue(KannadaBook(store).of(id).isEmpty())
        assertEquals(ShelfPlace(), ShelfBook(store).of(id)); assertEquals(LadderPlace(), LadderBook(store).of(id)); assertEquals(SentencePlace(), SentenceBook(store).of(id))
        assertEquals("a plan, a picture and a project are not history", Grade.ONE.journeys, PlanBook(store).of(id)!!.journeys)
        assertTrue(photos.file(id, "puppet").exists() && CraftBook(store).of(id).size == 1 && ColourBook(store).of(id, Colouring.PICTURES[0]).all { it == Crayon.BLUE })
        assertTrue(repo.records(id).isEmpty()); assertTrue(MasteryTracker(store).all(id).isEmpty()); assertTrue(Placement(store).all(id).isEmpty() && CheckUpBook(store).all(id).isEmpty() && GrowthBook(store).all(id).isEmpty())
        assertEquals(1, RewardBook(store).stickers(id).size); assertEquals(1, SavedWork(store).list(id).size)
        assertEquals("the first own writing stays, the scores go", 1, WritingBook(store).ink(id, "alone:cat")!!.first.size); assertTrue(WritingBook(store).done(id).isEmpty() && WritingBook(store).letters(id).isEmpty())
    }

    @Test fun lessonsReachTheParentDashboardAndReport() {
        val content = Content.parse(
            listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map(::File).first { it.exists() }.readText()
        )
        val id = repo.current().id
        assertFalse(LessonSummary.of(content, MasteryTracker(store).all(id), 0L).started)
        fill(id)
        var day = 0L
        repeat(3) { day += MasteryTracker.DAY_MS; MasteryTracker(store) { day }.apply(id, LessonOutcome("number:5", listOf(true, true, true), 0, true)) }
        val l = LessonSummary.of(content, MasteryTracker(store).all(id), System.currentTimeMillis())
        assertTrue(l.started)
        assertEquals(1, l.journeys.first { it.title == "Numbers to maths" }.mastered)
        assertEquals(listOf("A"), l.needsHelp)
        assertEquals(11, l.correct); assertEquals(12, l.answered); assertEquals(91, l.percent)
        assertEquals(1, l.journeys.first { it.title == "Letters to reading" }.traced)
        val s = ProgressSummarizer.summarize(repo.records(id), System.currentTimeMillis())
        assertEquals("a lesson counts as a session", 1, s.totalSessions)
        val text = ProgressReport.text("Asha", s, l)
        assertTrue(text, text.contains("Letters to reading: 1 of 26 met, 0 mastered, 1 traced") && text.contains("Practise together: A"))
    }
}
