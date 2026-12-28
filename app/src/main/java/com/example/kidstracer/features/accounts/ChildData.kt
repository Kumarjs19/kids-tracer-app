package com.example.kidstracer.features.accounts

import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.learning.RewardBook
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.worksheet.engine.SavedWork

/**
 * The one place that knows everything stored about a child, so "delete" really deletes.
 * Anything new that is saved per child must be added here; ChildDataTest checks that no key or value keeps the id.
 * The voice log is not included: it is shared by the whole phone and does not say which child spoke.
 */
class ChildData(private val store: KeyValueStore) {

    /** Removes the child and every record about them. False when they are the only child, who cannot be removed. */
    fun delete(studentId: String): Boolean {
        if (!ProgressRepository(store).deleteStudent(studentId)) return false
        ClassRepository(store).removeStudent(studentId)
        MasteryTracker(store).forget(studentId)
        RewardBook(store).forget(studentId)
        SavedWork(store).forget(studentId)
        return true
    }

    /** Clears practice history and lesson levels. Stickers, saved writing and submitted assignments stay. */
    fun clearHistory(studentId: String) {
        ProgressRepository(store).clearRecords(studentId)
        MasteryTracker(store).forget(studentId)
    }
}
