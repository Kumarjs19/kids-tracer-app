package com.example.kidstracer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import com.example.kidstracer.ui.art.SubjectPicture
import com.example.kidstracer.ui.art.SubjectArt
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.ui.art.Owl
import com.example.kidstracer.ui.art.TutuOwl

private fun c(rgb: Int) = Color(0xFF000000.toInt() or rgb)

object KidsColors {
    val ivory = c(DesignTokens.IVORY)
    val slate = c(DesignTokens.SLATE)
    val coral = c(DesignTokens.CORAL)
    val success = c(DesignTokens.SUCCESS)
    val star = c(DesignTokens.STAR)
    val starToCome = c(DesignTokens.STAR_TO_COME)
    val warning = c(DesignTokens.WARNING)
    val encourage = c(DesignTokens.ENCOURAGE)
    val deepCoral = Color(0xFFB5401C)
    val coralEdge = Color(0xFFD9663F)
    val whiteEdge = Color(0xFFDCD3C2)
    /** The same colour, darker: the lower edge of a [ChunkyButton]. */
    fun edgeOf(face: Color) = Color(face.red * .78f, face.green * .78f, face.blue * .78f)
}

enum class Subject(val rgb: Int) {
    READING(DesignTokens.READING), MATHS(DesignTokens.MATHS), SCIENCE(DesignTokens.SCIENCE), CREATIVITY(DesignTokens.CREATIVITY);
    val color: Color get() = c(rgb)
}

/** App-wide theme. Light only for now: a dark scheme must be contrast-tested before it ships. */
@Composable
fun KidsTheme(content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        // Words and filled buttons need a darker coral to be easy to read on ivory. The big action keeps the bright one.
        primary = KidsColors.deepCoral, onPrimary = Color.White,
        secondary = KidsColors.slate, onSecondary = Color.White,
        background = KidsColors.ivory, onBackground = KidsColors.slate,
        surface = KidsColors.ivory, onSurface = KidsColors.slate,
        surfaceVariant = Color.White, onSurfaceVariant = KidsColors.slate,
        primaryContainer = c(DesignTokens.READING), onPrimaryContainer = KidsColors.slate,
        error = KidsColors.encourage,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

/** A new page of a lesson glides in from the right. It can be used from the first moment, and stays still when the phone has animations off. */
@Composable
fun Modifier.enters(page: String): Modifier {
    val way = remember(page) { Animatable(1f) }
    LaunchedEffect(page) { if (Comfort.calm) way.snapTo(0f) else way.animateTo(0f, tween(280)) }
    return graphicsLayer { translationX = way.value * size.width * 0.18f; alpha = 1f - way.value }
}

/** A button with a thick lower edge that sinks when it is pressed, so a child feels that the tap worked. */
@Composable
fun ChunkyButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, face: Color = Color.White, edge: Color = KidsColors.whiteEdge, line: Color? = null,
    minHeight: Dp = DesignTokens.MIN_TOUCH_DP.dp, corner: Dp = 20.dp, side: Dp = 16.dp, content: @Composable BoxScope.() -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val sink by animateDpAsState(if (down) 5.dp else 0.dp, tween(70), label = "sink")
    val shape = RoundedCornerShape(corner)
    Box(
        modifier.heightIn(min = minHeight + 5.dp).clip(shape).background(if (down) Color.Transparent else edge)
            .clickable(touch, null, enabled = enabled, role = Role.Button, onClick = onClick).padding(top = sink, bottom = 5.dp - sink),
        propagateMinConstraints = true,
    ) {
        Box(Modifier.clip(shape).background(face).then(if (line != null) Modifier.border(2.dp, line, shape) else Modifier).padding(horizontal = side, vertical = 10.dp), contentAlignment = Alignment.Center, content = content)
    }
}

/** The one big action on a screen. Slate text on coral (see DesignTokens for why). */
@Composable
fun PrimaryActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val foot = LocalFoot.current
    // On a page that fits the screen it stands at the bottom edge. See [FitPage].
    if (foot != null) Pinned(foot.buttons) { PrimaryActionButton(text, onClick, modifier, enabled) }
    else ChunkyButton(onClick, modifier, enabled, face = if (enabled) KidsColors.coral else Color(0xFFE6DFD2), edge = if (enabled) KidsColors.coralEdge else KidsColors.whiteEdge) {
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = KidsColors.slate.copy(alpha = if (enabled) 1f else 0.6f))
    }
}

/** A way into the app with its own drawn picture. */
@Composable
fun PictureCard(topic: SubjectArt.Topic, title: String, subtitle: String, face: Color, modifier: Modifier = Modifier, /** For three next to each other on a phone. */ small: Boolean = false, onClick: () -> Unit) {
    ChunkyButton(onClick, modifier, face = face, edge = KidsColors.edgeOf(face), corner = if (small) 20.dp else 26.dp, side = if (small) 4.dp else 16.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SubjectPicture(topic, Modifier.size(if (small) 60.dp else 92.dp))
            Text(title, fontSize = if (small) 16.sp else 20.sp, maxLines = if (small) 1 else 2, softWrap = !small, fontWeight = FontWeight.Bold, color = KidsColors.slate, textAlign = TextAlign.Center)
            if (subtitle.isNotEmpty()) Text(subtitle, fontSize = 13.sp, color = KidsColors.slate, textAlign = TextAlign.Center)
        }
    }
}

/**
 * One answer to choose. The right one jumps up once and a wrong one shakes its head, so the child sees what happened
 * without reading. The colour, the words and the voice say the same.
 */
@Composable
fun AnswerButton(text: String, onClick: () -> Unit, enabled: Boolean, right: Boolean, wrong: Boolean, modifier: Modifier = Modifier) {
    // On a small phone all the answers have to fit under the question.
    val short = LocalConfiguration.current.screenHeightDp < 700
    val jump = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(right) { if (right && !Comfort.calm) { jump.animateTo(-14f, tween(140)); jump.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) } }
    LaunchedEffect(wrong) { if (wrong && !Comfort.calm) { for (x in listOf(-10f, 8f, -5f, 0f)) shake.animateTo(x, tween(80)) } }
    ChunkyButton(
        onClick, modifier.fillMaxWidth().offset { IntOffset(shake.value.dp.roundToPx(), jump.value.dp.roundToPx()) }, enabled,
        face = if (right) KidsColors.success else if (wrong) Color(0xFFFFE8CC) else Color.White,
        edge = if (right) Color(0xFF1B5E20) else if (wrong) Color(0xFFE9B97C) else KidsColors.whiteEdge,
        line = if (right) null else if (wrong) Color(0xFFE9B97C) else KidsColors.whiteEdge, minHeight = if (short) 56.dp else 64.dp,
    ) {
        // A picture has to be big enough to know what it is.
        val picture = text.length <= 8 && text.first().code > 0x2100 && text.none { it.isLetter() }
        Text(text, fontSize = if (picture) (if (short) 34.sp else 44.sp) else if (short) 24.sp else 28.sp, lineHeight = if (picture) (if (short) 40.sp else 52.sp) else if (short) 30.sp else 34.sp, textAlign = TextAlign.Center, color = if (right) Color.White else KidsColors.slate.copy(alpha = if (enabled || wrong) 1f else 0.6f)) }
}

/** How far the lesson has come: one thick bar that fills up, and the name of the step under it. */
@Composable
fun LessonStageIndicator(stages: List<String>, current: Int, modifier: Modifier = Modifier) {
    val part by animateFloatAsState((current + 0.5f) / stages.size.coerceAtLeast(1), tween(500), label = "progress")
    Box(
        modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(50)).background(Color(0xFFE6DFD2))
            .semantics { contentDescription = "Step ${current + 1} of ${stages.size}: ${stages.getOrNull(current).orEmpty()}" },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(part).clip(RoundedCornerShape(50)).background(Color(0xFF58B85C))) {
            // A line of light, so that the bar looks round.
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.4f)))
        }
    }
}

/**
 * Tutu the owl says something. [cheer] lifts its wings once, [thinking] is for "let's look again": never sad and never red.
 * Nothing it does blocks tapping.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MascotFeedback(message: String, modifier: Modifier = Modifier, cheer: Boolean = false, thinking: Boolean = false, /** False where the page must not move, as while a child writes. */ comeIntoView: Boolean = cheer || thinking) {
    val foot = LocalFoot.current
    if (foot != null && comeIntoView) Pinned(foot.said) { MascotFeedback(message, modifier, cheer, thinking, comeIntoView = false) } else MascotCard(message, modifier, cheer, thinking, comeIntoView)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MascotCard(message: String, modifier: Modifier, cheer: Boolean, thinking: Boolean, comeIntoView: Boolean) {
    // What an answer brought is often below the edge of a small phone. It comes into view with the two buttons under it.
    val self = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val below = with(LocalDensity.current) { 132.dp.toPx() }
    if (comeIntoView) LaunchedEffect(message, cheer) {
        // One moment for the page to grow, or there is nothing to scroll to yet.
        repeat(2) { withFrameNanos { } }
        self.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + below))
    }
    Row(
        modifier.fillMaxWidth().bringIntoViewRequester(self).onSizeChanged { size = it }.clip(RoundedCornerShape(20.dp)).background(if (cheer) Color(0xFFDFF5DC) else if (thinking) Color(0xFFFFEFD6) else Color.White).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TutuOwl(if (cheer) Owl.Mood.CHEER else if (thinking) Owl.Mood.OOPS else Owl.Mood.HAPPY, Modifier.size(76.dp), news = message)
        Text(message, fontSize = 18.sp, fontWeight = if (cheer) FontWeight.Bold else FontWeight.Normal, color = KidsColors.slate, modifier = Modifier.weight(1f))
    }
}

/** Stars earned in a lesson, shown big. 1 to 3. Effort always earns at least one. */
@Composable
fun StarRow(stars: Int, modifier: Modifier = Modifier) {
    val got = stars.coerceIn(1, 3)
    Row(modifier.clearAndSetSemantics { contentDescription = "$got of 3 stars" }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(3) { i ->
            // One star after the other lands on its place.
            val pop = remember { Animatable(0f) }
            LaunchedEffect(Unit) { delay(200L * i); pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
            Text(if (i < got) "⭐" else "☆", fontSize = 44.sp, modifier = Modifier.scale(if (i < got) pop.value else 1f))
        }
    }
}

/** Soft outlined card for secondary choices. */
@Composable
fun SoftCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White)
    Column((if (onClick != null) m.border(2.dp, KidsColors.whiteEdge, RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick) else m).padding(14.dp), content = content)
}

