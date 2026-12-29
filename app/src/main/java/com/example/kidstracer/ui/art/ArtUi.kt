package com.example.kidstracer.ui.art

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.kidstracer.features.worksheet.data.PathSink
import com.example.kidstracer.features.worksheet.data.StrokePath
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class Drawn(val path: Path, val color: Color, val width: Float)

private fun List<Mark>.drawn() = map { m ->
    val p = Path()
    StrokePath.emit(m.path, object : PathSink {
        override fun moveTo(x: Float, y: Float) = p.moveTo(x, y)
        override fun lineTo(x: Float, y: Float) = p.lineTo(x, y)
        override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = p.cubicTo(x1, y1, x2, y2, x3, y3)
    }, 1f, 1f, 0f, 0f)
    Drawn(p, Color(0xFF000000 or m.color.toLong()), m.width)
}

private fun DrawScope.show(marks: List<Drawn>, scale: Float, dx: Float, dy: Float) = withTransform({ translate(dx, dy); scale(scale, scale, Offset.Zero) }) {
    marks.forEach { if (it.width > 0f) drawPath(it.path, it.color, style = Stroke(it.width, cap = StrokeCap.Round)) else drawPath(it.path, it.color) }
}

/**
 * Tutu the owl. It blinks now and then, and lifts its wings once when it is glad. It is only company:
 * whatever it means is also said in words next to it, so a screen reader passes over it.
 */
@Composable
fun TutuOwl(mood: Owl.Mood, modifier: Modifier = Modifier) {
    val blink = remember { Animatable(0f) }
    val wings = remember { Animatable(0f) }
    LaunchedEffect(mood) {
        blink.snapTo(0f)
        if (mood == Owl.Mood.CHEER) { wings.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)); return@LaunchedEffect }
        wings.animateTo(0f, tween(200))
        while (true) {
            delay(Random.nextLong(2500, 6000))
            blink.animateTo(1f, tween(90)); blink.animateTo(0f, tween(130))
        }
    }
    Canvas(modifier.clearAndSetSemantics { }) {
        val k = min(size.width, size.height) / 100f
        show(Owl.draw(mood, blink.value, wings.value).drawn(), k, (size.width - 100 * k) / 2, (size.height - 100 * k) / 2)
    }
}

/** A line of a story, painted. The one it is about pops up when the line comes, and hops again when the child taps the picture. */
@Composable
fun StoryStage(picture: StoryPicture, modifier: Modifier = Modifier) {
    val land = remember { Scenery.draw(Scenery.Place.HOME).drawn() }
    val back = remember(picture) { picture.back.drawn() }
    val who = remember(picture) { picture.who.drawn() }
    val front = remember(picture) { picture.front.drawn() }
    val hop = remember(picture) { Animatable(0f) }
    val run = remember(picture) { Animatable(if (picture.runs) -1f else 0f) }
    var taps by remember(picture) { mutableIntStateOf(0) }
    LaunchedEffect(picture, taps) {
        if (picture.runs) { run.snapTo(-1f); run.animateTo(1f, tween(1300)); run.animateTo(0f, tween(700)) }
        hop.animateTo(-3.5f, tween(160)); hop.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
    }
    Canvas(
        // The words of the line are written below, so a screen reader does not need the picture.
        modifier.fillMaxWidth().aspectRatio(100f / 60f).clip(RoundedCornerShape(24.dp)).pointerInput(picture) { detectTapGestures { taps++ } }.clearAndSetSemantics { },
    ) {
        val k = size.width / 100f
        show(land, k, 0f, 0f)
        show(back, k, 0f, 0f)
        // Little steps while running, and one hop when it stands still.
        val step = if (run.isRunning) -abs(sin(run.value * 14f)) * 2.2f else hop.value
        show(who, k, run.value * 32f * k, step * k)
        show(front, k, 0f, 0f)
    }
}

/** The drawn picture of a subject. Its name always stands next to it. */
@Composable
fun SubjectPicture(topic: SubjectArt.Topic, modifier: Modifier = Modifier) {
    val marks = remember(topic) { SubjectArt.draw(topic).drawn() }
    Canvas(modifier.clearAndSetSemantics { }) {
        val k = min(size.width, size.height) / 100f
        show(marks, k, (size.width - 100 * k) / 2, (size.height - 100 * k) / 2)
    }
}

/** A painted landscape with [content] in front of it. It always fills the space; what does not fit is cut from the sky and the sides. */
@Composable
fun SceneBox(place: Scenery.Place, height: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val marks = remember(place) { Scenery.draw(place).drawn() }
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(24.dp))) {
        Canvas(Modifier.matchParentSize().clearAndSetSemantics { }) {
            val k = max(size.width / 100f, size.height / 60f)
            show(marks, k, (size.width - 100 * k) / 2, size.height - 60 * k)
        }
        content()
    }
}
