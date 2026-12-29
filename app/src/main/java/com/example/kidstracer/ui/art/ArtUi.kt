package com.example.kidstracer.ui.art

import com.example.kidstracer.ui.Comfort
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.graphicsLayer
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

private class Drawn(val path: Path, val brush: Brush, val width: Float, val bottom: Float, val left: Float, val right: Float, val alpha: Float)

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
    val brush = when {
        m.width > 0f -> SolidColor(c)
        m.low >= 0 && b.height > 0f -> Brush.verticalGradient(listOf(c, Color(0xFF000000 or m.low.toLong())), b.top, b.bottom)
        else -> lit(c, b)
    }
    Drawn(p, brush, m.width, b.bottom, b.left, b.right, m.alpha)
}

private fun DrawScope.show(marks: List<Drawn>, scale: Float, dx: Float, dy: Float) = withTransform({ translate(dx, dy); scale(scale, scale, Offset.Zero) }) {
    marks.forEach { if (it.width > 0f) drawPath(it.path, it.brush, it.alpha, Stroke(it.width, cap = StrokeCap.Round)) else drawPath(it.path, it.brush, it.alpha) }
}

/**
 * Tutu the owl. It blinks now and then, and lifts its wings once when it is glad. It is only company:
 * whatever it means is also said in words next to it, so a screen reader passes over it.
 */
@Composable
fun TutuOwl(mood: Owl.Mood, modifier: Modifier = Modifier, playful: Boolean = false, /** When this changes, it moves again. */ news: Any? = null) {
    val blink = remember { Animatable(0f) }
    val wings = remember { Animatable(0f) }
    val hop = remember { Animatable(0f) }
    var taps by remember { mutableIntStateOf(0) }
    // Tapped, it looks up in surprise, flaps and is itself again.
    var played by remember { mutableStateOf<Owl.Mood?>(null) }
    val face = played ?: mood
    LaunchedEffect(taps) {
        if (taps == 0 || Comfort.calm) return@LaunchedEffect
        played = Owl.Mood.SURPRISED; hop.animateTo(-.12f, tween(160)); hop.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
        played = Owl.Mood.CHEER; delay(1100); played = null
    }
    // Right: two hops. Not right yet: the head goes from side to side, and then it thinks along.
    val sway = remember { Animatable(0f) }
    LaunchedEffect(mood, news) {
        // What it was still doing about the answer before is over.
        played = null; sway.snapTo(0f)
        if (Comfort.calm) { hop.snapTo(0f); return@LaunchedEffect }
        if (mood == Owl.Mood.CHEER) repeat(2) { hop.animateTo(-.13f, tween(150)); hop.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
        if (mood == Owl.Mood.OOPS) { for (a in listOf(-9f, 8f, -5f, 0f)) sway.animateTo(a, tween(170)); delay(3500); played = Owl.Mood.THINK; delay(2500); played = null }
    }
    LaunchedEffect(face) {
        blink.snapTo(0f)
        if (Comfort.calm) { wings.snapTo(if (face == Owl.Mood.CHEER) 1f else 0f); return@LaunchedEffect }
        if (face == Owl.Mood.CHEER) { wings.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)); return@LaunchedEffect }
        wings.animateTo(0f, tween(200))
        while (true) {
            delay(Random.nextLong(2500, 6000))
            blink.animateTo(1f, tween(90)); blink.animateTo(0f, tween(130))
        }
    }
    Canvas(modifier.clearAndSetSemantics { }.graphicsLayer { translationY = hop.value * size.height; rotationZ = sway.value }.then(if (playful) Modifier.pointerInput(Unit) { detectTapGestures { taps++ } } else Modifier)) {
        val k = min(size.width, size.height) / 100f
        show(Owl.draw(face, blink.value, wings.value).drawn(), k, (size.width - 100 * k) / 2, (size.height - 100 * k) / 2)
    }
}

private const val TURN = 2 * PI.toFloat()

/** Goes from 0 to 1 again and again, and stands still on a calm screen. */
@Composable
private fun timeOf(ms: Int): State<Float> =
    if (Comfort.calm) remember { mutableFloatStateOf(.2f) }
    else rememberInfiniteTransition(label = "time").animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "time")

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
    val time by timeOf(12_000)
    var taps by remember(picture) { mutableIntStateOf(0) }
    LaunchedEffect(picture, taps) {
        if (Comfort.calm) { run.snapTo(0f); return@LaunchedEffect }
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

/** Paints once into a picture of the right size. Moving things in front of it then cost next to nothing. */
private fun Modifier.painted(paint: DrawScope.() -> Unit): Modifier = drawWithCache {
    val sheet = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
    CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(sheet), size, paint)
    onDrawBehind { drawImage(sheet) }
}

/**
 * A painted landscape with [content] in front of it. It always fills the space; what does not fit is cut from the sky and the sides.
 * Clouds drift, the beams of the sun turn, stars twinkle and a butterfly passes. All of it stands still when the phone has animations off.
 */
@Composable
fun SceneBox(place: Scenery.Place, height: Dp, modifier: Modifier = Modifier, clouds: Boolean = true, light: Light = Light.DAY, content: @Composable BoxScope.() -> Unit) {
    val land = remember(place, light) { Scenery.draw(place, light).drawn() }
    val sky = remember(place, clouds, light) { if (clouds) Scenery.clouds(place, light).drawn() else emptyList() }
    val night = light.dark || place == Scenery.Place.SCIENCE
    val beams = remember { Scenery.beams(12, 0xFFFBE0).drawn() }
    val wings = remember { List(5) { Scenery.butterfly(it / 4f).drawn() } }
    val time by timeOf(36_000)
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(24.dp))) {
        Box(Modifier.matchParentSize().clearAndSetSemantics { }.painted {
            val k = max(size.width / 100f, size.height / 60f)
            show(land, k, (size.width - 100 * k) / 2, size.height - 60 * k)
        })
        Canvas(Modifier.matchParentSize().clearAndSetSemantics { }) {
            val k = max(size.width / 100f, size.height / 60f); val dx = (size.width - 100 * k) / 2; val dy = size.height - 60 * k
            fun wave(times: Int, shift: Float = 0f) = sin(TURN * (time * times + shift))
            if (night) for (i in 0..9) {
                // Ten small stars take turns to flash.
                val glow = wave(9 + i % 4, i * .17f).coerceAtLeast(0f)
                drawCircle(Color(0xFFFFF6D0), (.35f + .35f * glow) * k, Offset(dx + (6f + (i * 37) % 88) * k, dy + (4f + (i * 23) % 24) * k), alpha = .25f + .75f * glow)
            } else {
                val evening = light == Light.EVENING
                val sun = Offset(dx + 86f * k, dy + (if (evening) 20f else 11f) * k)
                withTransform({ translate(sun.x, sun.y); rotate(30f * (time * 3 % 1f), Offset.Zero); scale(24f * k, 24f * k, Offset.Zero) }) { beams.forEach { drawPath(it.path, it.brush, .2f) } }
                drawCircle(if (evening) Color(0xFFFF9A5A) else Color(0xFFFFD84D), 6.4f * k, sun)
                drawCircle(Color.White, 1.9f * k, sun + Offset(-1.9f * k, -2f * k), alpha = .35f)
            }
            show(sky, k, dx + wave(1) * 5f * k, dy)
            if (!night) show(wings[(abs(wave(80)) * 4).toInt().coerceIn(0, 4)], k, dx + (50f + 40f * wave(2, .1f)) * k, dy + (30f + 6f * wave(5)) * k)
        }
        content()
    }
}

/** The empty meadow of a garden. It keeps its shape, so that whatever grows there stands where it was planted. */
@Composable
fun MeadowPicture(modifier: Modifier = Modifier) {
    val marks = remember { Scenery.meadow().drawn() }
    Box(modifier.clearAndSetSemantics { }.painted { show(marks, size.width / 100f, 0f, 0f) })
}

/** A tree, a house or a pond beside a trail. Only to look at. */
@Composable
fun PropPicture(prop: Scenery.Prop, modifier: Modifier = Modifier) {
    val marks = remember(prop) { Scenery.prop(prop).drawn() }
    Canvas(modifier.clearAndSetSemantics { }) { val k = min(size.width, size.height) / 40f; show(marks, k, (size.width - 40 * k) / 2, (size.height - 40 * k) / 2) }
}

/** The end of a lesson: Tutu cheers on a hill, with beams of light turning slowly behind it. */
@Composable
fun PrizeScene(modifier: Modifier = Modifier, mood: Owl.Mood = Owl.Mood.CHEER, front: @Composable BoxScope.() -> Unit = {}) {
    val beams = remember { Scenery.beams(14, 0xFFFFFF).drawn() }
    val flowers = remember { Scenery.prop(Scenery.Prop.FLOWERS).drawn() }
    val time by timeOf(24_000)
    Box(modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(24.dp)).clearAndSetSemantics { }, contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.matchParentSize()) {
            val c = Offset(size.width / 2, size.height * .56f)
            drawRect(Brush.radialGradient(listOf(Color(0xFFFFF6D6), Color(0xFFFFD98C), Color(0xFFFFB27A)), c, size.width * .62f))
            withTransform({ translate(c.x, c.y); rotate(360f * time, Offset.Zero); scale(size.width, size.width, Offset.Zero) }) { beams.forEach { drawPath(it.path, SolidColor(Color.White), .28f) } }
            val r = size.width * 1.1f
            drawCircle(Brush.verticalGradient(listOf(Color(0xFF9ADB8F), Color(0xFF5DB168)), size.height * .8f, size.height), r, Offset(c.x, size.height * .8f + r))
            val k = size.height * .32f / 40f
            show(flowers, k, size.width * .06f, size.height * .72f - 4 * k); show(flowers, k, size.width * .94f - 40 * k, size.height * .72f - 4 * k)
        }
        TutuOwl(mood, Modifier.padding(bottom = 22.dp).size(132.dp), playful = true)
        front()
    }
}
