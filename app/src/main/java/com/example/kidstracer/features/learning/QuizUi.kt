package com.example.kidstracer.features.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.Text

/** What a [Quiz] is about, with three examples. Tap one to hear it. */
@Composable
internal fun MeetQuiz(q: Quiz, title: String, voice: LessonVoice, onNext: () -> Unit) {
    fun speak(slow: Boolean = false) = voice.say("$title. ${q.teach} ${q.show.joinToString(" ") { "${it.word.trimEnd('.')}." }}", slow)
    LaunchedEffect(title, voice.ready) { speak() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(q.teach, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        q.show.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).clickable(onClickLabel = "Hear it") { voice.say(s.word, slow = true) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(s.emoji, fontSize = 44.sp)
                Text(s.word, fontSize = 22.sp, lineHeight = 28.sp)
            }
        }
        if (voice.ready) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { speak() }) { Text("🔊 Hear it again") }
            OutlinedButton(onClick = { speak(slow = true) }) { Text("🐢 Slowly") }
        }
        PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
    }
}
