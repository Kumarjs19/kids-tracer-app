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
import androidx.compose.ui.unit.dp
import com.example.kidstracer.features.mathteacher.ui.MathTeacherScreen
import com.example.kidstracer.features.voice.ui.VoiceQuizScreen
import com.example.kidstracer.features.worksheet.ui.WorksheetScreen
import com.example.kidstracer.features.abacus.AbacusScreen
import com.example.kidstracer.features.arithmetic.ArithmeticQuizScreen
import com.example.kidstracer.features.progress.DashboardScreen
import com.example.kidstracer.features.accounts.MyAssignmentsScreen
import com.example.kidstracer.features.accounts.TeacherDeskScreen
import com.example.kidstracer.features.learning.LearnScreen
import com.example.kidstracer.features.sketch.FreeTraceScreen
import com.example.kidstracer.features.progress.StudentChip
import com.example.kidstracer.features.progress.rememberProgressRepository
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

private enum class Screen { HOME, VOICE_QUIZ, MATH_TEACHER, WORKSHEETS, ARITHMETIC, ABACUS, DASHBOARD, MY_WORK, TEACHER_DESK, FREE_TRACE, LEARN }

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
                    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }
                    when (screen) {
                        Screen.HOME -> Home(
                            onLearn = { screen = Screen.LEARN },
                            onQuiz = { screen = Screen.VOICE_QUIZ },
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
                        Screen.DASHBOARD -> DashboardScreen(onBack = { screen = Screen.HOME })
                        Screen.MY_WORK -> MyAssignmentsScreen(onBack = { screen = Screen.HOME })
                        Screen.TEACHER_DESK -> TeacherDeskScreen(onBack = { screen = Screen.HOME })
                        Screen.FREE_TRACE -> FreeTraceScreen(onBack = { screen = Screen.HOME })
                        Screen.LEARN -> LearnScreen(onBack = { screen = Screen.HOME })
                    }
                }
            }
        }
    }
}

@Composable
private fun Home(
    onLearn: () -> Unit,
    onQuiz: () -> Unit,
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
        Text("Learn. Trace. Explore. Grow.", style = MaterialTheme.typography.titleMedium)
        Text("Kids Tracer", style = MaterialTheme.typography.headlineLarge)
        MascotFeedback("Hello! Let's learn something new today.")
        StudentChip(repo)
        PrimaryActionButton("▶  Continue learning", onLearn, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SubjectCard(Subject.READING, "🔤", "Reading", "Letters & words", Modifier.weight(1f), onClick = onLearn)
            SubjectCard(Subject.MATHS, "🔢", "Maths", "Quiz by voice", Modifier.weight(1f), onClick = onArithmetic)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SubjectCard(Subject.SCIENCE, "🔬", "Science", "", Modifier.weight(1f), comingSoon = true, onClick = {})
            SubjectCard(Subject.CREATIVITY, "🎨", "Creativity", "Trace a picture", Modifier.weight(1f), onClick = onFreeTrace)
        }
        Text("More to do", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        SoftCard(onClick = onWorksheets) { Text("✍  Worksheets & tracing", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onMyWork) { Text("📚  My assignments", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onAbacus) { Text("🧮  Abacus", style = MaterialTheme.typography.titleMedium) }
        Text("For grown-ups", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        SoftCard(onClick = onDashboard) { Text("📊  Parent dashboard", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onTeacherDesk) { Text("🎓  Teacher desk (assign & review)", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onTeacher) { Text("🎓  Ask the Maths Teacher (AI)", style = MaterialTheme.typography.titleMedium) }
        TextButton(onClick = onQuiz) { Text("🎤  Voice test (pilot)") }
    }
}
