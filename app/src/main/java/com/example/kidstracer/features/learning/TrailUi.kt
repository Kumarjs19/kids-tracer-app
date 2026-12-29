package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.art.PropPicture
import com.example.kidstracer.ui.art.Scenery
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

/** What stands beside the trail, one after the other. */
private fun beside(place: Scenery.Place) = when (place) {
    Scenery.Place.READING -> listOf(Scenery.Prop.TREE, Scenery.Prop.MUSHROOMS, Scenery.Prop.BOOKS, Scenery.Prop.POND, Scenery.Prop.HOUSE, Scenery.Prop.FLOWERS)
    Scenery.Place.SCIENCE -> listOf(Scenery.Prop.PLANET, Scenery.Prop.ROCKET)
    else -> listOf(Scenery.Prop.BLOCKS, Scenery.Prop.POND, Scenery.Prop.TREE, Scenery.Prop.HOUSE, Scenery.Prop.FLOWERS, Scenery.Prop.BUSH)
}

/** The meadow, or the night sky, that the trail runs through: colour at the top and at the bottom. */
private fun land(place: Scenery.Place) = when (place) {
    Scenery.Place.READING -> listOf(Color(0xFFF4EDB8), Color(0xFFBFE09A))
    Scenery.Place.SCIENCE -> listOf(Color(0xFF39477C), Color(0xFF6F86BC))
    else -> listOf(Color(0xFFD5F0D2), Color(0xFFA5D9A6))
}

/** From the top of a stop to its middle. */
private val MIDDLE = 56.dp

/** A road through a painted land, with big round stops. A ring around each fills up with its lessons, the owl waits at the next one, and all can be tapped. */
@Composable
fun LessonTrail(stops: List<TrailStop>, place: Scenery.Place, onOpen: (String) -> Unit) {
    val density = LocalDensity.current
    val large = density.fontScale > LARGE_TEXT
    val bends = if (large) straight else winding
    // The pictures belong to the round stops, so they keep their size when the text grows.
    val picture = with(density) { 48.dp.toSp() }
    val badge = with(density) { 32.dp.toSp() }
    val props = beside(place)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(land(place))).padding(top = 20.dp, bottom = 8.dp)) {
        stops.forEachIndexed { n, s ->
            val x = bends[n % bends.size]
            val to = bends[(n + 1) % bends.size]
            BoxWithConstraints(
                Modifier.fillMaxWidth().drawBehind {
                    if (n < stops.lastIndex) {
                        val from = Offset(size.width * x, MIDDLE.toPx()); val end = Offset(size.width * to, size.height + MIDDLE.toPx()); val half = (end.y - from.y) / 2
                        val road = Path().apply { moveTo(from.x, from.y); cubicTo(from.x, from.y + half, end.x, end.y - half, end.x, end.y) }
                        fun line(c: Color, w: Dp, dash: PathEffect? = null) = drawPath(road, c, style = Stroke(w.toPx(), cap = StrokeCap.Round, pathEffect = dash))
                        line(Color(0xFFD3AE76), 42.dp); line(Color(0xFFF8E6BF), 33.dp)
                        line(Color.White, 4.dp, PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 16.dp.toPx())))
                    }
                },
            ) {
                // On the side that the road leaves free.
                val right = if (x == 0.5f) to < x else x < 0.5f
                if (!large) PropPicture(props[n % props.size], Modifier.align(if (right) Alignment.TopEnd else Alignment.TopStart).padding(horizontal = 6.dp).size(92.dp))
                // As wide as fits on both sides of the middle of this stop.
                val wide = maxWidth * (2 * minOf(x, 1 - x)) - 12.dp
                Column(
                    Modifier.offset(x = maxWidth * x - wide / 2).width(wide).padding(bottom = 22.dp)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onOpen(s.journey.id) }.semantics { contentDescription = s.spoken },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        val face = if (s.finished) Color(0xFF8FD694) else if (s.next) Color(0xFFFFD75E) else Color.White
                        Box(
                            Modifier.size(MIDDLE * 2).drawBehind {
                                val r = size.minDimension / 2 - 8.dp.toPx(); val ring = 7.dp.toPx(); val deep = 6.dp.toPx()
                                // A thick button: shadow, lower edge, face, and light on its upper half.
                                drawCircle(Color(0x2E203018), r + 3.dp.toPx(), center + Offset(0f, deep + 4.dp.toPx()))
                                drawCircle(lerp(face, Color(0xFF6B5638), .38f), r, center + Offset(0f, deep)); drawCircle(face, r)
                                drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = .75f), Color.Transparent), center.y - r, center.y), r * .86f)
                                val at = Offset(center.x - r + ring / 2, center.y - r + ring / 2); val across = Size(2 * r - ring, 2 * r - ring)
                                drawArc(Color(0x26203018), 0f, 360f, false, at, across, style = Stroke(ring))
                                if (s.met > 0) drawArc(Color(0xFF2E9E4F), -90f, 360f * s.met / s.journey.items.size.coerceAtLeast(1), false, at, across, style = Stroke(ring, cap = StrokeCap.Round))
                            },
                            contentAlignment = Alignment.Center,
                        ) { Text(s.journey.emoji, fontSize = picture, modifier = Modifier.clearAndSetSemantics { }) }
                        if (s.next) TutuOwl(Owl.Mood.HAPPY, Modifier.offset(x = 20.dp).size(60.dp))
                        else if (s.finished) Text("⭐", fontSize = badge, modifier = Modifier.clearAndSetSemantics { })
                    }
                    Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .94f)).padding(horizontal = 6.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.journey.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = KidsColors.slate)
                        Text("${s.met} of ${s.journey.items.size} done", style = MaterialTheme.typography.bodySmall, color = KidsColors.slate)
                    }
                }
            }
        }
    }
}
