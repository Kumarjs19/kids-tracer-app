package com.example.kidstracer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.example.kidstracer.features.voice.ui.VoiceQuizScreen

/**
 * TEMPORARY entry point: launches the Kannada/English voice feasibility pilot.
 * Replace with the real app navigation once the pilot decision is made.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface { VoiceQuizScreen(onBack = { finish() }) }
            }
        }
    }
}
