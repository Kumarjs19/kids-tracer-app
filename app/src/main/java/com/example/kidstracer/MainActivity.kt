package com.example.kidstracer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.kidstracer.features.mathteacher.ui.MathTeacherScreen
import com.example.kidstracer.features.voice.ui.VoiceQuizScreen
import com.example.kidstracer.features.worksheet.ui.WorksheetScreen

private enum class Screen { HOME, VOICE_QUIZ, MATH_TEACHER, WORKSHEETS }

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
                    var screen by remember { mutableStateOf(Screen.HOME) }
                    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }
                    when (screen) {
                        Screen.HOME -> Home(
                            onQuiz = { screen = Screen.VOICE_QUIZ },
                            onTeacher = { screen = Screen.MATH_TEACHER },
                            onWorksheets = { screen = Screen.WORKSHEETS },
                        )
                        Screen.VOICE_QUIZ -> VoiceQuizScreen(onBack = { screen = Screen.HOME })
                        Screen.MATH_TEACHER -> MathTeacherScreen(onBack = { screen = Screen.HOME })
                        Screen.WORKSHEETS -> WorksheetScreen(onBack = { screen = Screen.HOME })
                    }
                }
            }
        }
    }
}

@Composable
private fun Home(onQuiz: () -> Unit, onTeacher: () -> Unit, onWorksheets: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Kids Tracer", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(32.dp))
        Button(onClick = onTeacher, Modifier.fillMaxWidth().height(72.dp)) { Text("🧮  Maths Teacher") }
        Spacer(Modifier.height(16.dp))
        Button(onClick = onWorksheets, Modifier.fillMaxWidth().height(72.dp)) { Text("✍  Worksheets & tracing") }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onQuiz, Modifier.fillMaxWidth().height(72.dp)) { Text("🎤  Voice quiz pilot") }
    }
}
