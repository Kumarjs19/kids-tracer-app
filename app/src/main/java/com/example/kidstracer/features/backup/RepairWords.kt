package com.example.kidstracer.features.backup

import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.worksheet.engine.AssignmentStore

/** What a grown-up reads when saved data was damaged. Plain words, what is still there, and what to do. */
object RepairWords {
    private fun about(key: String) = when (key.substringBeforeLast('_').takeIf { it == Restore.K_PAGES || it == Restore.K_WRITING } ?: key) {
        ProgressRepository.K_STUDENTS -> "The list of children"
        ProgressRepository.K_RECORDS -> "The list of practice results"
        ClassRepository.K_ASSIGN -> "The list of assignments"
        ClassRepository.K_SUBS -> "The work that was sent to the teacher"
        Restore.K_PAGES -> "The unfinished worksheets"
        Restore.K_WRITING -> "A child's writing journey"
        AssignmentStore.KEY -> "The list of worksheets saved by name"
        KeptStore.FILE -> "Everything saved on this phone"
        else -> "A part of a child's lesson progress"
    }

    fun of(n: SetAsideNote): String = if (n.key == KeptStore.FILE && n.repair == Repair.PART)
        "The phone could not finish the latest saves. Everything saved before them is still here, but the newest work may be missing. Is there room left on the phone?"
    else "${about(n.key)} was damaged. " + when (n.repair) {
        Repair.COPY -> "The second copy on this phone took its place, so nothing should be missing."
        Repair.PART ->
            if (n.key == ProgressRepository.K_STUDENTS) "The children and their work are still here, but a name may be missing. Please check the names in the Teacher desk, under Students."
            else "What could still be read was kept. Something may be missing."
        Repair.LOST -> "It could not be read, and there was no second copy. If you have a backup file, restore it."
    }
}
