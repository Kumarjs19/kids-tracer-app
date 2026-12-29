package com.example.kidstracer.features.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.kidstracer.ui.art.Owl
import com.example.kidstracer.ui.art.TutuOwl

/** Where the middle of each stop is, as a part of the width: the trail winds from side to side. */
private val winding = listOf(0.3f, 0.5f, 0.7f, 0.5f)

/** With large text a title needs the whole width, so the trail goes straight down. */
private val straight = listOf(0.5f)
private const val LARGE_TEXT = 1.3f

/** A winding trail of big round stops. Green with a star is finished, the owl waits at the next one, and all can be tapped. */
@Composable
fun LessonTrail(stops: List<TrailStop>, onOpen: (String) -> Unit) {
    val density = LocalDensity.current
    val bends = if (density.fontScale > LARGE_TEXT) straight else winding
    // The pictures belong to the round stops, so they keep their size when the text grows.
    val picture = with(density) { 44.dp.toSp() }
    val badge = with(density) { 32.dp.toSp() }
    Column(Modifier.fillMaxWidth()) {
        stops.forEachIndexed { n, s ->
            val x = bends[n % bends.size]
            val to = bends[(n + 1) % bends.size]
            BoxWithConstraints(
                Modifier.fillMaxWidth().drawBehind {
                    if (n < stops.lastIndex) drawLine(
                        Color(0xFFFFB74D), Offset(size.width * x, 48.dp.toPx()), Offset(size.width * to, size.height + 48.dp.toPx()),
                        8.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(2f, 22.dp.toPx())),
                    )
                },
            ) {
                // As wide as fits on both sides of the middle of this stop.
                val wide = maxWidth * (2 * minOf(x, 1 - x))
                Column(
                    Modifier.offset(x = maxWidth * x - wide / 2).width(wide).padding(bottom = 18.dp)
                        .clickable(role = Role.Button) { onOpen(s.journey.id) }.semantics { contentDescription = s.spoken },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        Box(
                            Modifier.size(96.dp).clip(CircleShape).background(if (s.finished) Color(0xFFC8E6C9) else if (s.next) Color(0xFFFFE082) else Color.White)
                                .border(if (s.next) 5.dp else 3.dp, if (s.next) Color(0xFFE65100) else Color(0xFF90A4AE), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text(s.journey.emoji, fontSize = picture, modifier = Modifier.clearAndSetSemantics { }) }
                        if (s.next) TutuOwl(Owl.Mood.HAPPY, Modifier.offset(x = 14.dp).size(52.dp))
                        else if (s.finished) Text("⭐", fontSize = badge, modifier = Modifier.clearAndSetSemantics { })
                    }
                    // The page colour behind the words keeps the dots of the trail out of them.
                    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.journey.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        Text("${s.met} of ${s.journey.items.size} done", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
