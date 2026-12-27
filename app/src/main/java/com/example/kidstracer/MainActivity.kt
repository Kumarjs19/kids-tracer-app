package com.example.kidstracer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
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
import com.example.kidstracer.features.progress.StudentChip
import com.example.kidstracer.features.progress.rememberProgressRepository
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

private enum class Screen { HOME, VOICE_QUIZ, MATH_TEACHER, WORKSHEETS, ARITHMETIC, ABACUS, DASHBOARD }

/**
 * TEMPORARY entry point while the real app navigation does not exist yet.
 * Both voice experiments are reachable from here; nothing else is wired.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface {
                    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
                    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }
                    when (screen) {
                        Screen.HOME -> Home(
                            onQuiz = { screen = Screen.VOICE_QUIZ },
                            onTeacher = { screen = Screen.MATH_TEACHER },
                            onWorksheets = { screen = Screen.WORKSHEETS },
                            onArithmetic = { screen = Screen.ARITHMETIC },
                            onAbacus = { screen = Screen.ABACUS },
                            onDashboard = { screen = Screen.DASHBOARD },
                        )
                        Screen.VOICE_QUIZ -> VoiceQuizScreen(onBack = { screen = Screen.HOME })
                        Screen.MATH_TEACHER -> MathTeacherScreen(onBack = { screen = Screen.HOME })
                        Screen.WORKSHEETS -> WorksheetScreen(onBack = { screen = Screen.HOME })
                        Screen.ARITHMETIC -> ArithmeticQuizScreen(onBack = { screen = Screen.HOME })
                        Screen.ABACUS -> AbacusScreen(onBack = { screen = Screen.HOME })
                        Screen.DASHBOARD -> DashboardScreen(onBack = { screen = Screen.HOME })
                    }
                }
            }
        }
    }
}

@Composable
private fun Home(
    onQuiz: () -> Unit,
    onTeacher: () -> Unit,
    onWorksheets: () -> Unit,
    onArithmetic: () -> Unit,
    onAbacus: () -> Unit,
    onDashboard: () -> Unit,
) {
    val repo = rememberProgressRepository()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Kids Tracer", style = MaterialTheme.typography.headlineLarge)
        StudentChip(repo)
        Button(onClick = onWorksheets, Modifier.fillMaxWidth().height(68.dp)) { Text("✍  Worksheets & tracing") }
        Button(onClick = onArithmetic, Modifier.fillMaxWidth().height(68.dp)) { Text("➕  Maths quiz (voice)") }
        Button(onClick = onAbacus, Modifier.fillMaxWidth().height(68.dp)) { Text("🧮  Abacus") }
        OutlinedButton(onClick = onTeacher, Modifier.fillMaxWidth().height(60.dp)) { Text("🎓  Ask the Maths Teacher (AI)") }
        OutlinedButton(onClick = onDashboard, Modifier.fillMaxWidth().height(60.dp)) { Text("📊  Teacher / parent dashboard") }
        TextButton(onClick = onQuiz) { Text("🎤  Voice test (pilot)") }
    }
}
