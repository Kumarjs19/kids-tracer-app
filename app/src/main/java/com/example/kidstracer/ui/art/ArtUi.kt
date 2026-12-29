package com.example.kidstracer.ui.art

import kotlinx.coroutines.launch
import kotlin.math.PI
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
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

private class Drawn(val path: Path, val brush: Brush, val width: Float, val bottom: Float, val left: Float, val right: Float)

/** Light falls from the top left: every shape is a little lighter there and a little darker at its lower edge. */
private fun lit(c: Color, b: Rect): Brush = if (b.width <= 0f || b.height <= 0f) SolidColor(c)
    else Brush.linearGradient(listOf(lerp(c, Color.White, .22f), c, lerp(c, Color(0xFF2B2140), .12f)), Offset(b.left, b.top), Offset(b.left + b.width * .3f, b.bottom))

private fun List<Mark>.drawn() = map { m ->
    val p = Path()
    StrokePath.emit(m.path, object : PathSink {
        override fun moveTo(x: Float, y: Float) = p.moveTo(x, y)
        override fun lineTo(x: Float, y: Float) = p.lineTo(x, y)
        override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = p.cubicTo(x1, y1, x2, y2, x3, y3)
    }, 1f, 1f, 0f, 0f)
    val c = Color(0xFF000000 or m.color.toLong()); val b = p.getBounds()
    Drawn(p, if (m.width > 0f) SolidColor(c) else lit(c, b), m.width, b.bottom, b.left, b.right)
}

private fun DrawScope.show(marks: List<Drawn>, scale: Float, dx: Float, dy: Float) = withTransform({ translate(dx, dy); scale(scale, scale, Offset.Zero) }) {
    marks.forEach { if (it.width > 0f) drawPath(it.path, it.brush, style = Stroke(it.width, cap = StrokeCap.Round)) else drawPath(it.path, it.brush) }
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

private const val TURN = 2 * PI.toFloat()

/**
 * A line of a story, painted and alive: the one it is about walks in, breathes, blinks and hops when the child taps the picture,
 * clouds drift and a butterfly passes. With animations switched off on the phone, everything stands still in its place.
 */
@Composable
fun StoryStage(picture: StoryPicture, modifier: Modifier = Modifier) {
    val land = remember { Scenery.draw(Scenery.Place.HOME).drawn() }
    val clouds = remember { Scenery.clouds(Scenery.Place.HOME).drawn() }
    val wings = remember { List(5) { Scenery.butterfly(it / 4f).drawn() } }
    val back = remember(picture) { picture.back.drawn() }
    val who = remember(picture) { picture.who.drawn() }
    val blink = remember(picture) { picture.blink.drawn() }
    val front = remember(picture) { picture.front.drawn() }
    val feet = remember(picture) { who.maxOfOrNull { it.bottom } ?: 55f }
    val middle = remember(picture) { ((who.minOfOrNull { it.left } ?: 0f) + (who.maxOfOrNull { it.right } ?: 100f)) / 2 }
    val wide = remember(picture) { (who.maxOfOrNull { it.right } ?: 60f) - (who.minOfOrNull { it.left } ?: 40f) }
    val hop = remember(picture) { Animatable(0f) }
    val run = remember(picture) { Animatable(if (picture.runs) -1f else 0f) }
    val squash = remember(picture) { Animatable(1f) }
    val time by rememberInfiniteTransition(label = "life").animateFloat(0f, 1f, infiniteRepeatable(tween(12_000, easing = LinearEasing)), label = "time")
    var taps by remember(picture) { mutableIntStateOf(0) }
    LaunchedEffect(picture, taps) {
        if (picture.runs) { run.snapTo(-1f); run.animateTo(1f, tween(1300)); run.animateTo(0f, tween(700)) }
        // Down before the jump, long in the air, flat when it lands.
        squash.animateTo(.9f, tween(110)); launch { squash.animateTo(1.07f, tween(150)) }
        hop.animateTo(-5f, tween(180)); hop.animateTo(0f, tween(150)); squash.snapTo(.92f)
        squash.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
    }
    Canvas(
        // The words of the line are written below, so a screen reader does not need the picture.
        modifier.fillMaxWidth().aspectRatio(100f / 60f).clip(RoundedCornerShape(24.dp)).pointerInput(picture) { detectTapGestures { taps++ } }.clearAndSetSemantics { },
    ) {
        val k = size.width / 100f; val wave = { times: Int, shift: Float -> sin(TURN * (time * times + shift)) }
        show(land, k, 0f, 0f)
        show(clouds, k, wave(1, 0f) * 5f * k, 0f)
        show(back, k, 0f, 0f)
        val lift = if (run.isRunning) -abs(sin(run.value * 14f)) * 2.2f else hop.value
        val x = run.value * 32f
        // The shadow stays on the ground and gets smaller while somebody is in the air.
        if (feet > 54f) { val r = wide * .36f * (1f + lift * .05f); drawOval(Color(0x33203018), Offset((middle + x - r) * k, 53.8f * k), Size(2 * r * k, 3f * k)) }
        val breath = 1f + .014f * wave(4, 0f)
        withTransform({
            translate(x * k, lift * k)
            // Leans forward while it runs.
            if (run.isRunning) rotate(if (run.targetValue > run.value) 5f else -5f, Offset(middle * k, feet * k))
            scale(2f - squash.value * breath, squash.value * breath, Offset(middle * k, feet * k))
        }) { show(if ((time * 3.3f) % 1f in .5f..0.54f) blink else who, k, 0f, 0f) }
        show(front, k, 0f, if (picture.floats) wave(5, .2f) * 1.3f * k else 0f)
        show(wings[(abs(wave(26, 0f)) * 4).toInt().coerceIn(0, 4)], k, (50f + 44f * wave(1, .1f)) * k, (15f + 6f * wave(3, 0f)) * k)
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
fun SceneBox(place: Scenery.Place, height: Dp, modifier: Modifier = Modifier, clouds: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val marks = remember(place) { Scenery.draw(place).drawn() }
    val sky = remember(place, clouds) { if (clouds) Scenery.clouds(place).drawn() else emptyList() }
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(24.dp))) {
        Canvas(Modifier.matchParentSize().clearAndSetSemantics { }) {
            val k = max(size.width / 100f, size.height / 60f)
            show(marks, k, (size.width - 100 * k) / 2, size.height - 60 * k)
            show(sky, k, (size.width - 100 * k) / 2, size.height - 60 * k)
        }
        content()
    }
}
