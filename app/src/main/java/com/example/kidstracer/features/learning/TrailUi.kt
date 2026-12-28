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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Where the middle of each stop is, as a part of the width: the trail winds from side to side. */
private val bends = listOf(0.25f, 0.5f, 0.75f, 0.5f)

/** A winding trail of big round stops. Green with a star is finished, the owl waits at the next one, and all can be tapped. */
@Composable
fun LessonTrail(stops: List<TrailStop>, onOpen: (String) -> Unit) {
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
                val wide = maxWidth / 2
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
                        ) { Text(s.journey.emoji, fontSize = 44.sp, modifier = Modifier.clearAndSetSemantics { }) }
                        if (s.next || s.finished) Text(if (s.next) "🦉" else "⭐", fontSize = 32.sp, modifier = Modifier.clearAndSetSemantics { })
                    }
                    Text(s.journey.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text("${s.met} of ${s.journey.items.size} done", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
