package com.example.kidstracer.features.backup

import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.Student
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RestoreEdgeCasesTest {
    @Test fun keepsAStarterProfileThatAlreadyHasChildSpecificData() {
        val phone = mapOf(
            ProgressRepository.K_STUDENTS to ProgressRepository.encodeStudents(
                listOf(Student("phone-child", "Student 1"))
            ),
            "custom_phone-child" to "saved",
        )
        val backup = BackupContent(
            madeMs = 0L,
            values = mapOf(
                ProgressRepository.K_STUDENTS to ProgressRepository.encodeStudents(
                    listOf(Student("backup-child", "ರವಿ"))
                )
            ),
            sheets = null,
        )

        val plan = Restore.plan(phone, null, backup)!!

        assertNull(plan.starter)
        assertEquals(listOf("Student 1"), plan.untouched)
        assertEquals(listOf("ರವಿ"), plan.added)
        assertEquals("saved", phone["custom_phone-child"])
    }
}
