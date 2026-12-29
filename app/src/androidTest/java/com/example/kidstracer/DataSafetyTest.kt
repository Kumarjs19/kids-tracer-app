package com.example.kidstracer

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kidstracer.features.accounts.TeacherDeskScreen
import com.example.kidstracer.features.backup.BackupButton
import com.example.kidstracer.features.backup.BackupWork
import com.example.kidstracer.features.backup.Backups
import com.example.kidstracer.features.backup.DataNotes
import com.example.kidstracer.features.backup.Practice
import com.example.kidstracer.features.backup.Replaced
import com.example.kidstracer.features.backup.RestorePlan
import com.example.kidstracer.features.backup.RestoreQuestion
import com.example.kidstracer.features.backup.keptStore
import com.example.kidstracer.features.learning.craftPhotos
import com.example.kidstracer.features.mathteacher.data.ParentPin
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Damaged data, backup and restore with the phone's own files. The rules are covered by the unit tests. All children are invented. */
@RunWith(AndroidJUnit4::class)
class DataSafetyTest {
    @get:Rule val ui = createComposeRule()
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = SharedPrefsStore(context)
    private val prefs = context.getSharedPreferences("math_teacher", Context.MODE_PRIVATE)
    private val repo = ProgressRepository(store)
    private val file = File(context.cacheDir, "data-safety-test.zip")

    @Before fun start() = clean()
    @After fun stop() = clean()
    private fun clean() { prefs.edit().clear().commit(); keptStore(context).aside.forgetAll(); file.delete() }

    @Test fun aDamagedListOfChildrenIsRepairedAndTheGrownUpIsTold() {
        repo.saveProfile(repo.current().id, "Asha", "Grade 1", "", ""); repo.addStudent("Ravi")
        prefs.edit().putString("students_v1", prefs.getString("students_v1", "")!!.dropLast(9)).commit()
        assertEquals(listOf("Asha", "Ravi"), repo.students().map { it.name })
        ui.setContent { DataNotes() }
        ui.onNodeWithText("The list of children was damaged.", substring = true).assertIsDisplayed()
        ui.onNodeWithText("OK, I have read this").performClick()
        ui.onNodeWithText("Saved data was repaired", substring = true).assertDoesNotExist()
        assertTrue(keptStore(context).aside.unseen().isEmpty()); assertEquals(1, keptStore(context).aside.notes().size)
    }

    @Test fun aBackupFileBringsAChildAndTheirPhotoBack() {
        val id = repo.saveProfile(repo.current().id, "Asha", "Grade 1", "", "").student!!.id
        repo.record(Activity.QUIZ, "ADD", 3, 4, id)
        val photo = craftPhotos(context).file(id, "puppet").apply { parentFile!!.mkdirs(); writeText("photo") }
        val backups = Backups(context); val at = Uri.fromFile(file)
        assertTrue(backups.save(at).startsWith("The backup is saved"))
        prefs.edit().clear().commit(); photo.delete(); repo.current()
        val opened = backups.open(at).getOrThrow()
        assertEquals(listOf("Asha"), opened.plan.added)
        assertEquals("Restored: Asha.", backups.restore(opened))
        assertEquals("Asha", repo.current().name); assertEquals(3, repo.records(id).single().correct); assertEquals("photo", photo.readText())
        craftPhotos(context).forget(id)
        file.writeBytes(file.readBytes().dropLast(40).toByteArray())
        assertTrue(backups.open(at).exceptionOrNull()!!.message!!.contains("Nothing was changed"))
    }

    /** The grown-ups' pages lock after five minutes, also while a file is being chosen. */
    @Test fun aBackupGoesOnWhenThePageLocksAndTheResultIsShownAfterwards() {
        repo.saveProfile(repo.current().id, "Asha", "Grade 1", "", "")
        val work = BackupWork.of(context); var page by mutableStateOf(true); var again = 0
        ui.setContent { if (page) BackupButton { again++ } }
        ui.runOnIdle { work.save(Uri.fromFile(file)); page = false }
        ui.waitUntil(10_000) { !work.busy }
        ui.runOnIdle { page = true }
        ui.onNodeWithText("The backup is saved", substring = true).assertExists()
        ui.runOnIdle { work.open(Uri.fromFile(file)); page = false }
        ui.waitUntil(10_000) { !work.busy }
        ui.runOnIdle { page = true }
        // Practice in the meantime changes what would be lost, so the question is asked again.
        repo.record(Activity.QUIZ, "ADD", 3, 4)
        ui.onNodeWithText("Replace and restore").performClick()
        ui.waitUntil(10_000) { !work.busy }
        ui.onNodeWithText("newer work, which would be lost", substring = true).assertExists(); assertEquals(0, again); assertEquals(1, repo.records().size)
        ui.onNodeWithText("Replace and restore").performClick()
        ui.waitUntil(10_000) { again == 1 }
        ui.onNodeWithText("Restored: Asha.").assertExists()
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("Restored: Asha.").assertDoesNotExist()
    }

    @Test fun theWarningNamesWhoIsReplacedBeforeAnythingHappens() {
        var yes = 0; var no = 0
        val plan = RestorePlan(listOf(Replaced("Asha", Practice(5, 9_000_000_000L), Practice(1, 1L))), listOf("Meena"), listOf("Ravi"), emptyList(), setOf("a"), null, emptyMap(), null)
        ui.setContent { Box(Modifier.width(320.dp)) { RestoreQuestion(1L, plan, false, onSaveFirst = {}, onYes = { yes++ }, onNo = { no++ }) } }
        ui.onNodeWithText("saved for Asha will be replaced", substring = true).assertIsDisplayed()
        ui.onNodeWithText("newer work, which would be lost", substring = true).assertExists()
        ui.onNodeWithText("stays as it is: Ravi", substring = true).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Cancel").performClick(); assertEquals(0 to 1, yes to no)
        ui.onNodeWithText("Replace and restore").performClick(); assertEquals(1 to 1, yes to no)
    }

    @Test fun backupIsBehindTheGrownUpsPin() {
        ParentPin(store, { System.currentTimeMillis() }).set("1234")
        ui.setContent { TeacherDeskScreen(onBack = {}) }
        ui.onNodeWithText("Backup and restore", substring = true).assertDoesNotExist()
        ui.onNode(hasText("PIN") and hasSetTextAction()).performTextInput("1234"); ui.onNodeWithText("Unlock").performClick()
        ui.onNode(hasText("Students") and hasClickAction()).performClick()
        ui.onNodeWithText("Backup and restore", substring = true).performScrollTo().performClick()
        ui.onNodeWithText("Save a backup file").assertIsDisplayed(); ui.onNodeWithText("Restore from a file").assertExists()
    }
}
