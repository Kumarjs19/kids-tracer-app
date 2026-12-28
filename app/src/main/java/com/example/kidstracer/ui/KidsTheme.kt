package com.example.kidstracer.ui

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
    val encourage = c(DesignTokens.ENCOURAGE)
}

enum class Subject(val rgb: Int) {
    READING(DesignTokens.READING), MATHS(DesignTokens.MATHS), SCIENCE(DesignTokens.SCIENCE), CREATIVITY(DesignTokens.CREATIVITY);
    val color: Color get() = c(rgb)
}

/** App-wide theme. Light only for now: a dark scheme must be contrast-tested before it ships. */
@Composable
fun KidsTheme(content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        primary = KidsColors.coral, onPrimary = KidsColors.slate,
        secondary = KidsColors.slate, onSecondary = Color.White,
        background = KidsColors.ivory, onBackground = KidsColors.slate,
        surface = KidsColors.ivory, onSurface = KidsColors.slate,
        surfaceVariant = Color.White, onSurfaceVariant = KidsColors.slate,
        primaryContainer = c(DesignTokens.READING), onPrimaryContainer = KidsColors.slate,
        error = KidsColors.encourage,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

/** The one big action on a screen. Slate text on coral (see DesignTokens for why). */
@Composable
fun PrimaryActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(20.dp),
        modifier = modifier.heightIn(min = DesignTokens.MIN_TOUCH_DP.dp),
    ) { Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

/** A big, colour-coded card for a subject. [comingSoon] cards are visibly inactive and say so. */
@Composable
fun SubjectCard(
    subject: Subject, emoji: String, title: String, subtitle: String,
    modifier: Modifier = Modifier, comingSoon: Boolean = false, onClick: () -> Unit,
) {
    val bg = if (comingSoon) subject.color.copy(alpha = DesignTokens.COMING_SOON_ALPHA.toFloat()) else subject.color
    Column(
        modifier
            .heightIn(min = 120.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .semantics { contentDescription = if (comingSoon) "$title, coming soon" else title }
            .clickable(enabled = !comingSoon, role = Role.Button, onClick = onClick)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(emoji, fontSize = 40.sp)
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = KidsColors.slate, textAlign = TextAlign.Center)
        Text(if (comingSoon) "Coming soon" else subtitle, fontSize = 13.sp, color = KidsColors.slate, textAlign = TextAlign.Center)
    }
}

/**
 * One answer to choose. The right one jumps up once and a wrong one shakes its head, so the child sees what happened
 * without reading. The colour, the words and the voice say the same.
 */
@Composable
fun AnswerButton(text: String, onClick: () -> Unit, enabled: Boolean, right: Boolean, wrong: Boolean, modifier: Modifier = Modifier) {
    val jump = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(right) { if (right) { jump.animateTo(-14f, tween(140)); jump.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) } }
    LaunchedEffect(wrong) { if (wrong) { for (x in listOf(-10f, 8f, -5f, 0f)) shake.animateTo(x, tween(80)) } }
    Button(
        enabled = enabled, onClick = onClick, shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth().offset { IntOffset(shake.value.dp.roundToPx(), jump.value.dp.roundToPx()) }.heightIn(min = 64.dp),
        colors = if (right) ButtonDefaults.buttonColors(disabledContainerColor = KidsColors.success, disabledContentColor = Color.White) else ButtonDefaults.buttonColors(),
    ) { Text(text, fontSize = 28.sp, textAlign = TextAlign.Center) }
}

/** Shows which stage of a lesson the child is on. Filled = done, ring = now. Not colour-only: it also prints the names. */
@Composable
fun LessonStageIndicator(stages: List<String>, current: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().semantics { contentDescription = "Step ${current + 1} of ${stages.size}: ${stages.getOrNull(current).orEmpty()}" },
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top,
    ) {
        stages.forEachIndexed { i, name ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                val done = i < current
                Box(
                    Modifier.size(if (i == current) 30.dp else 24.dp).clip(RoundedCornerShape(50))
                        .background(if (done) KidsColors.success else if (i == current) KidsColors.coral else Color(0xFFE6DFD2)),
                    contentAlignment = Alignment.Center,
                ) { Text(if (done) "✓" else "${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (done) Color.White else KidsColors.slate) }
                Text(name, fontSize = 11.sp, color = KidsColors.slate, maxLines = 1)
            }
        }
    }
}

/**
 * Tutu the owl says something. [cheer] lifts its wings once, [thinking] is for "let's look again": never sad and never red.
 * Nothing it does blocks tapping.
 */
@Composable
fun MascotFeedback(message: String, modifier: Modifier = Modifier, cheer: Boolean = false, thinking: Boolean = false) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TutuOwl(if (cheer) Owl.Mood.CHEER else if (thinking) Owl.Mood.THINK else Owl.Mood.HAPPY, Modifier.size(72.dp))
        Text(message, fontSize = 18.sp, color = KidsColors.slate, modifier = Modifier.weight(1f))
    }
}

/** Stars earned in a lesson, shown big. 1 to 3. Effort always earns at least one. */
@Composable
fun StarRow(stars: Int, modifier: Modifier = Modifier) {
    Text(
        "⭐".repeat(stars.coerceIn(1, 3)) + "☆".repeat(3 - stars.coerceIn(1, 3)),
        fontSize = 40.sp, modifier = modifier.semantics { contentDescription = "${stars.coerceIn(1, 3)} of 3 stars" },
    )
}

/** Soft outlined card for secondary choices. */
@Composable
fun SoftCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White)
    Column((if (onClick != null) m.clickable(role = Role.Button, onClick = onClick) else m).padding(14.dp), content = content)
}

