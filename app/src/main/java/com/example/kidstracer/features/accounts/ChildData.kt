package com.example.kidstracer.features.accounts

import com.example.kidstracer.features.arithmetic.VoiceAttemptLog
import com.example.kidstracer.features.learning.CheckUpBook
import com.example.kidstracer.features.learning.ColourBook
import com.example.kidstracer.features.learning.CraftBook
import com.example.kidstracer.features.learning.CraftPhotos
import com.example.kidstracer.features.learning.DayPlans
import com.example.kidstracer.features.learning.GrowthBook
import com.example.kidstracer.features.learning.HomeBook
import com.example.kidstracer.features.learning.LessonAttempts
import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.learning.Placement
import com.example.kidstracer.features.learning.RewardBook
import com.example.kidstracer.features.learning.KannadaBook
import com.example.kidstracer.features.learning.LadderBook
import com.example.kidstracer.features.learning.PlanBook
import com.example.kidstracer.features.learning.SentenceBook
import com.example.kidstracer.features.learning.ShelfBook
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.worksheet.engine.WritingBook

/**
 * The one place that knows everything stored about a child, so "delete" really deletes.
 * Anything new that is saved per child must be added here; ChildDataTest checks that no key or value keeps the id.
 * The voice log is shared by the whole phone and does not say which child spoke, so it is cleared only with the last child.
 */
class ChildData(private val store: KeyValueStore, private val photos: CraftPhotos) {

    /**
     * Removes the child and every record about them. False when there is no such child.
     * It is one change, so that a stop half way never leaves a part of a deleted child behind.
     */
    fun delete(studentId: String): Boolean {
        val all = ProgressRepository(store).students()
        val last = all.size == 1
        if (all.none { it.id == studentId }) return false
        store.forgetSetAside(if (last) null else listOf(studentId) + all.filter { it.id == studentId }.map { it.name })
        store.together { deleteFrom(it, studentId, last) }
        store.settle()
        photos.forget(studentId)
        return true
    }

    private fun deleteFrom(store: KeyValueStore, studentId: String, last: Boolean) {
        ProgressRepository(store).deleteStudent(studentId)
        if (last) VoiceAttemptLog(store).clear()
        LessonAttempts(store).forget(studentId)
        ClassRepository(store).removeStudent(studentId)
        NoticeBook(store).forget(studentId)
        MasteryTracker(store).forget(studentId)
        Placement(store).forget(studentId)
        DayPlans(store).forget(studentId)
        HomeBook(store).forget(studentId)
        CheckUpBook(store).forget(studentId)
        GrowthBook(store).forget(studentId)
        ShelfBook(store).forget(studentId)
        LadderBook(store).forget(studentId)
        SentenceBook(store).forget(studentId)
        KannadaBook(store).forget(studentId)
        RewardBook(store).forget(studentId)
        SavedWork(store).forget(studentId)
        WritingBook(store).forget(studentId)
        ColourBook(store).forget(studentId)
        CraftBook(store).forget(studentId)
        PlanBook(store).forget(studentId)
    }

    /** Clears practice history and lesson levels. Stickers, saved writing, pictures, projects, submitted assignments and the plan stay. */
    fun clearHistory(studentId: String) {
        ProgressRepository(store).clearRecords(studentId)
        MasteryTracker(store).forget(studentId)
        Placement(store).forget(studentId)
        DayPlans(store).forget(studentId)
        HomeBook(store).forget(studentId)
        CheckUpBook(store).forget(studentId)
        GrowthBook(store).forget(studentId)
        ShelfBook(store).forget(studentId)
        LadderBook(store).forget(studentId)
        SentenceBook(store).forget(studentId)
        KannadaBook(store).forget(studentId)
        LessonAttempts(store).forget(studentId)
        WritingBook(store).clearPractice(studentId)
    }
}
