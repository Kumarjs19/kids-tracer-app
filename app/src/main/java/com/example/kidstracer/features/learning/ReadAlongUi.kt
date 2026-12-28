package com.example.kidstracer.features.learning

import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit

/**
 * A line of a story. The word being spoken has a yellow background, and tapping a word says it: sounds first when all of
 * them are recorded. A voice that does not report its words lights nothing up, rather than a guess that runs ahead.
 */
@Composable
fun ReadLine(line: String, voice: LessonVoice, sounds: Map<String, List<String>>, size: TextUnit, modifier: Modifier = Modifier, onHelp: () -> Unit = {}) {
    val lit = voice.reading?.takeIf { it.first == line }?.let { ReadAlong.words(line).getOrNull(it.second) }
    val text = buildAnnotatedString {
        append(line)
        if (lit != null) addStyle(SpanStyle(background = Color(0xFFFFE082), color = Color(0xFF3E2723)), lit.first, lit.last + 1)
    }
    ClickableText(text, modifier, TextStyle(fontSize = size, lineHeight = size * 1.35f, textAlign = TextAlign.Center, color = LocalContentColor.current)) { index ->
        val n = ReadAlong.at(line, index)
        if (n >= 0 && voice.ready && voice.soundOn) { onHelp(); voice.sayWord(line, n, sounds[ReadAlong.word(line, n)]) }
    }
}
