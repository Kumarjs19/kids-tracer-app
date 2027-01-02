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
class ChildData(
    private val store: KeyValueStore, private val photos: CraftPhotos, private val removals: Removals,
    /** Throws away the copies of papers that were made to be sent. They have children's names on them. */
    private val papers: () -> Unit = {},
) {
    /**
     * Removes the child and every record about them, in this order: the wish is noted, the records go in one save, and only when that save is
     * really on the phone do the photos and everything else go. So a stop or a full phone at any point leaves either the whole child, or
     * a deletion that [finish] completes. Nothing is ever called deleted that could still come back.
     */
    fun delete(studentId: String): Removal {
        val all = ProgressRepository(store).students()
        val child = all.firstOrNull { it.id == studentId }
        val noted = removals.of(studentId)
        val job = child?.let { RemovalJob(it.id, it.name, all.size == 1) } ?: noted ?: return Removal.NO_CHILD
        if (child != null) {
            if (!removals.add(job)) return if (noted != null) Removal.WAITING else Removal.FAILED
            if (!store.surely { deleteFrom(it, studentId, job.last) }) return Removal.WAITING
        } else if (!store.settle()) return Removal.UNFINISHED // gone here, but perhaps not on the phone yet
        store.forgetSetAside(if (job.last) null else listOf(job.id, job.name))
        papers()
        if (!photos.forget(studentId)) return Removal.UNFINISHED
        removals.end(studentId)
        return Removal.DONE
    }

    /** Goes on with every deletion that the phone could not finish before. */
    fun finish() { removals.all().forEach { delete(it.id) } }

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

    /** Clears practice history and lesson levels. Stickers, saved writing, pictures, projects, submitted assignments and the plan stay. False when the phone could not save it; then nothing is gone. */
    fun clearHistory(studentId: String): Boolean = store.surely { clearHistoryIn(it, studentId) }

    private fun clearHistoryIn(store: KeyValueStore, studentId: String) {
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
