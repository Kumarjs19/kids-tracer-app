package com.example.kidstracer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import com.example.kidstracer.ui.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.kidstracer.ui.art.Owl
import com.example.kidstracer.ui.art.SceneBox
import com.example.kidstracer.ui.art.Scenery
import com.example.kidstracer.ui.art.TutuOwl
import com.example.kidstracer.features.mathteacher.ui.MathTeacherScreen
import com.example.kidstracer.features.voice.ui.VoiceQuizScreen
import com.example.kidstracer.features.worksheet.ui.WorksheetScreen
import com.example.kidstracer.features.abacus.AbacusScreen
import com.example.kidstracer.features.arithmetic.ArithmeticQuizScreen
import com.example.kidstracer.features.progress.DashboardScreen
import com.example.kidstracer.features.accounts.MyAssignmentsScreen
import com.example.kidstracer.features.accounts.TeacherDeskScreen
import com.example.kidstracer.features.learning.CheckUpScreen
import com.example.kidstracer.features.learning.LearnScreen
import com.example.kidstracer.features.learning.NextUp
import com.example.kidstracer.features.learning.NextUpCard
import com.example.kidstracer.features.learning.RecordSoundsScreen
import com.example.kidstracer.features.learning.StartCheckScreen
import com.example.kidstracer.features.learning.StickerBookScreen
import com.example.kidstracer.features.sketch.FreeTraceScreen
import com.example.kidstracer.features.progress.StudentChip
import com.example.kidstracer.features.progress.rememberProgressRepository
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

private enum class Screen { HOME, VOICE_QUIZ, MATH_TEACHER, WORKSHEETS, ARITHMETIC, ABACUS, DASHBOARD, MY_WORK, TEACHER_DESK, FREE_TRACE, LEARN, STICKERS, RECORD_SOUNDS, START_CHECK, CHECK_UP }

/**
 * TEMPORARY entry point while the real app navigation does not exist yet.
 * Both voice experiments are reachable from here; nothing else is wired.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KidsTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
                    var startJourney by rememberSaveable { mutableStateOf<String?>(null) }
                    var startItem by rememberSaveable { mutableStateOf<String?>(null) }
                    var startPath by rememberSaveable { mutableStateOf<String?>(null) }
                    var startRevision by rememberSaveable { mutableStateOf(false) }
                    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }
                    when (screen) {
                        Screen.HOME -> Home(
                            onLearn = { path -> startPath = path; startJourney = null; startItem = null; startRevision = false; screen = Screen.LEARN },
                            onStart = { startPath = null; startJourney = it.journey.id; startItem = it.item.id; startRevision = it.revision; screen = Screen.LEARN },
                            onStickers = { screen = Screen.STICKERS },
                            onCheck = { screen = Screen.START_CHECK },
                            onCheckUp = { screen = Screen.CHECK_UP },
                            onTeacher = { screen = Screen.MATH_TEACHER },
                            onWorksheets = { screen = Screen.WORKSHEETS },
                            onArithmetic = { screen = Screen.ARITHMETIC },
                            onAbacus = { screen = Screen.ABACUS },
                            onDashboard = { screen = Screen.DASHBOARD },
                            onMyWork = { screen = Screen.MY_WORK },
                            onTeacherDesk = { screen = Screen.TEACHER_DESK },
                            onFreeTrace = { screen = Screen.FREE_TRACE },
                        )
                        Screen.VOICE_QUIZ -> VoiceQuizScreen(onBack = { screen = Screen.HOME })
                        Screen.MATH_TEACHER -> MathTeacherScreen(onBack = { screen = Screen.HOME })
                        Screen.WORKSHEETS -> WorksheetScreen(onBack = { screen = Screen.HOME })
                        Screen.ARITHMETIC -> ArithmeticQuizScreen(onBack = { screen = Screen.HOME })
                        Screen.ABACUS -> AbacusScreen(onBack = { screen = Screen.HOME })
                        Screen.DASHBOARD -> DashboardScreen(onBack = { screen = Screen.HOME }, onVoiceTest = { screen = Screen.VOICE_QUIZ }, onRecordSounds = { screen = Screen.RECORD_SOUNDS })
                        Screen.RECORD_SOUNDS -> RecordSoundsScreen(onBack = { screen = Screen.HOME })
                        Screen.MY_WORK -> MyAssignmentsScreen(onBack = { screen = Screen.HOME })
                        Screen.TEACHER_DESK -> TeacherDeskScreen(onBack = { screen = Screen.HOME })
                        Screen.FREE_TRACE -> FreeTraceScreen(onBack = { screen = Screen.HOME })
                        Screen.LEARN -> LearnScreen(onBack = { screen = Screen.HOME }, startJourney = startJourney, startItem = startItem, startRevision = startRevision, path = startPath, onCheck = { screen = Screen.START_CHECK })
                        Screen.CHECK_UP -> CheckUpScreen(onBack = { screen = Screen.HOME })
                        Screen.START_CHECK -> StartCheckScreen(onBack = { screen = Screen.HOME })
                        Screen.STICKERS -> StickerBookScreen(onBack = { screen = Screen.HOME })
                    }
                }
            }
        }
    }
}

@Composable
private fun Home(
    /** With the id of a path, or null for every lesson. */
    onLearn: (String?) -> Unit,
    onStart: (NextUp.Pick) -> Unit,
    onStickers: () -> Unit,
    onCheck: () -> Unit,
    onCheckUp: () -> Unit,
    onTeacher: () -> Unit,
    onWorksheets: () -> Unit,
    onArithmetic: () -> Unit,
    onAbacus: () -> Unit,
    onDashboard: () -> Unit,
    onMyWork: () -> Unit,
    onTeacherDesk: () -> Unit,
    onFreeTrace: () -> Unit,
) {
    val repo = rememberProgressRepository()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SceneBox(Scenery.Place.HOME, 230.dp) {
            Column(Modifier.align(Alignment.TopCenter).padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Kids Tracer", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("Learn. Trace. Explore. Grow.", style = MaterialTheme.typography.titleMedium)
            }
            TutuOwl(Owl.Mood.HAPPY, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).size(118.dp))
        }
        SoftCard { Text("Hello! I'm Tutu. Let's learn something new today.", style = MaterialTheme.typography.titleMedium) }
        // Rebuild the card when another child is chosen, so nobody sees someone else's next lesson or stickers.
        var childChanges by remember { mutableIntStateOf(0) }
        StudentChip(repo, onChanged = { childChanges++ })
        key(childChanges) { NextUpCard(onStart = onStart, onCheck = onCheck, onCheckUp = onCheckUp, onStickers = onStickers) }
        PrimaryActionButton("✍  Worksheets & tracing", onWorksheets, Modifier.fillMaxWidth())
        OutlinedButton(onClick = { onLearn(null) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("📖  All lessons") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SubjectCard(Subject.READING, "🔤", "Reading", "Letters, words, stories", Modifier.weight(1f), onClick = { onLearn("reading") })
            SubjectCard(Subject.MATHS, "🔢", "Maths", "Numbers & sums", Modifier.weight(1f), onClick = { onLearn("maths") })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SubjectCard(Subject.SCIENCE, "🔬", "Science", "Sort & try things", Modifier.weight(1f), onClick = { onLearn("science") })
            SubjectCard(Subject.CREATIVITY, "🎨", "Creativity", "Trace a picture", Modifier.weight(1f), onClick = onFreeTrace)
        }
        SubjectCard(Subject.MATHS, "📐", "Shapes", "Shapes, size, weight & time", Modifier.fillMaxWidth(), onClick = { onLearn("shapes") })
        Text("More to do", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        SoftCard(onClick = onMyWork) { Text("📚  My assignments", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onArithmetic) { Text("🎤  Maths quiz by voice", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onAbacus) { Text("🧮  Abacus", style = MaterialTheme.typography.titleMedium) }
        Text("For grown-ups", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        SoftCard(onClick = onDashboard) { Text("📊  Parent dashboard", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onTeacherDesk) { Text("🎓  Teacher desk (assign & review)", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onTeacher) { Text("🎓  Ask the Maths Teacher (AI)", style = MaterialTheme.typography.titleMedium) }
    }
}
