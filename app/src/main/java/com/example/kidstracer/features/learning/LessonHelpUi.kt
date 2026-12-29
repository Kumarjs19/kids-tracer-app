package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.Subject

/** The clap of the clapping games. A phone that cannot play it still shows the beats. */
internal class ClapSound {
    private val track: AudioTrack? = runCatching {
        val pcm = SoundClip.clap()
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(SoundClip.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build().also { it.write(pcm, 0, pcm.size) }
    }.getOrNull()

    fun play() { runCatching { track?.run { stop(); reloadStaticData(); play() } } }
    fun close() { runCatching { track?.release() } }
}

/** A word in its beats. Tap it: the voice says the word, then each part jumps with one clap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BeatRow(beats: Beats, voice: LessonVoice, emoji: String = "") {
    var now by remember(beats) { mutableIntStateOf(-1) }
    fun play() = voice.clap(beats.word, beats.parts.size) { now = it }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KidsColors.ivory).clickable { play() }
            .clearAndSetSemantics {
                contentDescription = "${beats.word}, ${beats.parts.size} ${if (beats.parts.size == 1) "clap" else "claps"}"
                onClick("Hear the claps") { play(); true }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(emoji.ifEmpty { "👏" }, fontSize = 26.sp)
        // Long words and large text go on to a second row instead of being cut.
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            beats.parts.forEachIndexed { i, part ->
                val size by animateFloatAsState(if (now == i) 1.18f else 1f, label = "beat")
                Text(
                    part, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = KidsColors.slate,
                    modifier = Modifier.padding(vertical = 2.dp).scale(size).clip(RoundedCornerShape(12.dp))
                        .background(if (now == i) Subject.READING.color else Color.White).padding(horizontal = 7.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** A drum to clap on. It counts the taps and never says right or wrong: the child compares the count with the answers. */
@Composable
internal fun ClapPad(voice: LessonVoice) {
    var taps by remember { mutableIntStateOf(0) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { if (taps < 6) taps++; voice.clapOnce() }, Modifier.weight(1f).heightIn(min = 64.dp)) {
            Text(if (taps == 0) "🥁 Clap here" else "👏".repeat(taps), fontSize = 20.sp, textAlign = TextAlign.Center,
                modifier = if (taps == 0) Modifier else Modifier.semantics { contentDescription = "$taps ${if (taps == 1) "clap" else "claps"}. Clap again" })
        }
        if (taps > 0) TextButton(onClick = { taps = 0 }) { Text("Start again") }
    }
}

/** "You picked" above "It is", with the difference marked by colour and by an underline. */
@Composable
internal fun SideBySideCard(s: SideBySide) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((title, line) in listOf("You picked" to s.picked, "It is" to s.answer)) {
            val number = line.label.toIntOrNull() != null
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$title ${line.label}" }, verticalAlignment = Alignment.CenterVertically) {
                Text(if (number) "$title ${line.label}" else title, style = MaterialTheme.typography.bodyMedium, color = KidsColors.slate, modifier = Modifier.width(96.dp))
                androidx.compose.material3.Text(buildAnnotatedString {
                    for ((part, differs) in line.parts)
                        if (differs) withStyle(SpanStyle(color = KidsColors.encourage, fontWeight = FontWeight.Bold, textDecoration = if (number) null else TextDecoration.Underline)) { append(part) }
                        else append(part)
                }, fontSize = if (number) 15.sp else 32.sp, lineHeight = if (number) 20.sp else 40.sp, letterSpacing = if (number) 1.sp else 4.sp, color = KidsColors.slate)
            }
        }
    }
}
