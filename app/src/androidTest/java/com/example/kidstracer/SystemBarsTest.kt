package com.example.kidstracer

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** From Android 15 an app is drawn behind the status bar and the buttons of the phone. Nothing to read or to tap may be there. */
@RunWith(AndroidJUnit4::class)
class SystemBarsTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val context: Context = tools.targetContext
    private lateinit var app: ActivityScenario<MainActivity>

    @Before fun start() {
        context.getSharedPreferences("math_teacher", Context.MODE_PRIVATE).edit().clear().commit()
        ProgressRepository(SharedPrefsStore(context)).current()
        app = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun stop() = app.close()

    private fun waitFor(m: SemanticsMatcher) = ui.waitUntil(20_000) { ui.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String, exact: Boolean = false) {
        val m = hasText(text, substring = !exact) and hasClickAction()
        waitFor(m); runCatching { ui.onNode(m).performScrollTo() }; ui.onNode(m).performClick(); ui.waitForIdle()
    }
    private fun back() { app.onActivity { it.onBackPressedDispatcher.onBackPressed() }; ui.waitForIdle() }

    private fun insets(type: Int): Insets {
        var found = Insets.NONE
        app.onActivity { found = ViewCompat.getRootWindowInsets(it.window.decorView)!!.getInsets(type) }
        return found
    }

    /** Looks at every word and every button that can be seen now. */
    private fun clear(name: String) {
        ui.waitForIdle()
        val bars = insets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
        var wide = 0; var high = 0
        app.onActivity { wide = it.window.decorView.width; high = it.window.decorView.height }
        val all = ui.onAllNodes(hasClickAction() or SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Text)).fetchSemanticsNodes().filter { it.boundsInWindow.width > 0 && it.boundsInWindow.height > 0 }
        assertTrue("$name shows nothing", all.isNotEmpty())
        for (n in all) {
            val b = n.boundsInWindow
            assertTrue("$name: ${n.config} at $b is behind the bars $bars of $wide x $high", b.top >= bars.top - 1 && b.left >= bars.left - 1 && b.right <= wide - bars.right + 1 && b.bottom <= high - bars.bottom + 1)
        }
        photo(name)
    }

    /** The whole screen with its bars, in the log of the test run. The Android 11 image of the build server cannot draw one. */
    private fun photo(name: String) {
        if (Build.VERSION.SDK_INT < 35) return
        SystemClock.sleep(700)
        val whole = tools.uiAutomation.takeScreenshot() ?: return
        val small = Bitmap.createScaledBitmap(whole.copy(Bitmap.Config.ARGB_8888, false), 400, 400 * whole.height / whole.width, true)
        val out = ByteArrayOutputStream(); small.compress(Bitmap.CompressFormat.JPEG, 80, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP).chunked(3000).forEachIndexed { n, part -> Log.i("KTPIC", "bars_$name $n $part") }
    }

    @Test fun nothingIsBehindTheBars() {
        waitFor(hasText("Today's plan", substring = true)); clear("home")
        app.onActivity { a -> WindowCompat.getInsetsController(a.window, a.window.decorView).let { assertTrue("dark signs on the light bars", it.isAppearanceLightStatusBars && (Build.VERSION.SDK_INT < 26 || it.isAppearanceLightNavigationBars)) } }
        if (Build.VERSION.SDK_INT >= 35) assertTrue("this phone should draw behind the bars", insets(WindowInsetsCompat.Type.systemBars()).let { it.top > 0 && it.bottom > 0 })
        for (subject in listOf("Reading", "Maths", "Writing", "Shapes", "Science", "Kannada")) { tap(subject, exact = true); clear(subject.lowercase()); back(); waitFor(hasText("Today's plan", substring = true)) }
        tap("Play and make"); clear("play")
        for ((card, name) in listOf("trace a picture" to "drawing", "Colouring" to "colouring", "Make something" to "crafts", "Abacus" to "abacus", "Maths quiz by voice" to "quiz", "My assignments" to "assignments")) {
            tap(card); clear(name); back(); waitFor(hasText("Play and make") and !hasClickAction())
        }
        back(); waitFor(hasText("Today's plan", substring = true))
        tap("For grown-ups"); tap("Ask the Maths Teacher"); clear("teacher"); back()
    }

    @Test fun aLessonAndItsButtonStayClearAlsoSideways() {
        tap("All lessons"); tap("Letters to reading"); clear("list")
        ui.onNode(hasText("A") and hasClickAction()).performScrollTo().performClick(); waitFor(hasText("Next") and hasClickAction()); clear("lesson")
        app.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }; SystemClock.sleep(1500); clear("lesson_sideways")
        app.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }; SystemClock.sleep(1500); clear("lesson_again")
    }

    @Test fun theWritingPageUsesTheWholeScreenAndComesBack() {
        tap("Writing", exact = true); tap("Worksheets"); clear("worksheets"); tap("Write on the full worksheet"); clear("page")
        tap("Full"); SystemClock.sleep(1000); clear("page_full")
        tap("Exit"); SystemClock.sleep(1000); clear("page_after")
    }

    private fun shell(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(tools.uiAutomation.executeShellCommand(command)).use { it.readBytes() }

    /** Only here: in other tests a keyboard that slides in moves the buttons away from the finger. */
    @Test fun theKeyboardLeavesTheFieldInView() {
        shell("settings put secure show_ime_with_hard_keyboard 1")
        try {
            tap("For grown-ups"); tap("Parent dashboard"); clear("pin")
            ui.onNode(hasSetTextAction()).performClick()
            if (Build.VERSION.SDK_INT >= 35) ui.waitUntil(15_000) { insets(WindowInsetsCompat.Type.ime()).bottom > 0 }
            SystemClock.sleep(1000); clear("pin_keyboard")
        } finally { shell("settings put secure show_ime_with_hard_keyboard 0") }
    }
}
