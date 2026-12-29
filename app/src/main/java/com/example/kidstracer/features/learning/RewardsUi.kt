package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.abs
import com.example.kidstracer.ui.counted
import com.example.kidstracer.ui.art.PropPicture
import com.example.kidstracer.ui.art.MeadowPicture
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val confettiColours = listOf(Color(0xFFFF9570), Color(0xFFFFD54F), Color(0xFF81C784), Color(0xFF64B5F6), Color(0xFFBA68C8))

/** A short burst of paper pieces. Purely decorative, so it is hidden from screen readers by carrying no description. */
@Composable
fun Confetti(play: Boolean, modifier: Modifier = Modifier) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(play) { if (play) { t.snapTo(0f); t.animateTo(1f, tween(2600, easing = LinearOutSlowInEasing)) } }
    val bits = remember { List(64) { Triple(Random.nextFloat() * 6.28f, 0.35f + Random.nextFloat() * 0.65f, confettiColours[it % confettiColours.size]) } }
    if (!play || t.value >= 1f) return
    Canvas(modifier.fillMaxSize()) {
        val reach = size.minDimension * 1.1f
        bits.forEach { (angle, speed, colour) ->
            val d = reach * speed * t.value
            val c = Offset(center.x + cos(angle) * d * 1.4f, center.y + sin(angle) * d + 260f * t.value * t.value)
            // Each piece of paper turns over while it falls, so it gets thin and wide again.
            val w = 5.dp.toPx() * (.6f + speed); val h = w * 1.7f * (.15f + .85f * abs(cos(angle * 3 + t.value * 22f * speed)))
            rotate(angle * 57f + 500f * t.value * speed, c) { drawRect(colour.copy(alpha = ((1f - t.value) * 2.5f).coerceAtMost(1f)), Offset(c.x - w / 2, c.y - h / 2), Size(w, h)) }
        }
    }
}

@Composable
fun NewStickerCard(item: LearningItem) {
    val pop = remember { Animatable(0.3f) }
    LaunchedEffect(item.id) { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1))) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(item.emoji, fontSize = 52.sp, modifier = Modifier.scale(pop.value))
            Column {
                Text("New sticker!", style = MaterialTheme.typography.titleMedium)
                Text("${item.name} is in your sticker book, and something new grows in your garden.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Three dots for today's adventure. Nothing is lost on a day with none. */
@Composable
fun DailyAdventure(done: Int, celebrate: Boolean = false, modifier: Modifier = Modifier) {
    val goal = RewardBook.DAILY_GOAL
    val shown = done.coerceAtMost(goal)
    Column(modifier.semantics { contentDescription = "Today's adventure: $shown of $goal lessons" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (done >= goal) (if (celebrate) "Today's adventure complete! 🌟" else "Today's adventure complete 🌟") else "Today's adventure", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(goal) { i -> Box(Modifier.size(22.dp).clip(CircleShape).background(if (i < shown) Color(0xFFFFB300) else Color(0xFFE0E0E0))) }
        }
    }
}

/** Home card: one clear next step plus today's progress, so a child never meets a menu first. */
@Composable
fun NextUpCard(onStart: (NextUp.Pick) -> Unit, onCheck: () -> Unit, onCheckUp: () -> Unit, onStickers: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val content = remember { runCatching { Content.parse(context.assets.open("learning_journeys.json").bufferedReader().use { it.readText() }) }.getOrNull() }
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val plan = remember(content) { content?.let { DayPlans(store).today(it, learner) }.orEmpty() }
    val now = plan.firstOrNull { !it.done }
    // Only offered once the plan is done, as a small extra.
    val more = remember(content) { if (content == null || now != null) null else NextUp.pick(content, MasteryTracker(store).all(learner), System.currentTimeMillis(), Placement(store).all(learner), PlanBook(store).of(learner)?.journeys.orEmpty().toSet()) }
    // Offered while a child is new. Later it stays on the list of lessons.
    val isNew = remember { MasteryTracker(store).all(learner).size < 3 && Placement(store).all(learner).isEmpty() }
    val rewards = remember { RewardBook(store) }
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (plan.isNotEmpty() && now == null) "Today's plan is done 🌟" else "Today's plan", style = MaterialTheme.typography.titleLarge)
            plan.forEach { PlanRow(it, now = it == now) }
            now?.pick?.let { pick ->
                Text(pick.item.emoji, fontSize = 56.sp)
                Text(
                    if (pick.revision) "Let's remember ${pick.item.name}!" else "Next: ${pick.journey.title} – ${pick.item.name}",
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                )
                if (pick.why.isNotEmpty()) Text(pick.why, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                PrimaryActionButton("▶  Play", { onStart(pick) }, Modifier.fillMaxWidth())
            }
            if (plan.isNotEmpty() && now == null) {
                Text(ENOUGH, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                more?.let { p -> TextButton(onClick = { onStart(p) }) { Text("One more: ${p.item.name}") } }
            }
            val checkUp = remember(content) { content != null && CheckUp.ready(content, MasteryTracker(store).all(learner), CheckUpBook(store).last(learner), System.currentTimeMillis()) }
            if (checkUp) OutlinedButton(onClick = onCheckUp, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("🏅  Show what you know") }
            if (isNew) OutlinedButton(onClick = onCheck, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("🧭  Find my starting place") }
            val count = remember { rewards.stickers(learner).size }
            OutlinedButton(onClick = onStickers, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("🌻  My garden and stickers ($count)") }
        }
    }
}

/** One lesson of today's plan: a tick when it is done, and a coloured background when it is next. */
@Composable
private fun PlanRow(step: DayStep, now: Boolean) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (now) Color(0xFFFFF3E0) else Color.Transparent).padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { stateDescription = if (step.done) "done" else if (now) "next" else "later" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (step.done) "✅" else step.part.emoji, fontSize = 24.sp)
        Text(step.part.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(step.pick.item.name, Modifier.widthIn(max = 110.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
    }
}

/** Every item has a sticker place. Empty places are faint outlines; mastered ones get a gold ring. */
/** The child's garden. The newest thing pops up, so that the child sees what the last sticker brought. */
@Composable
private fun GardenView(stickers: Int) {
    val things = remember(stickers) { Garden.of(stickers) }
    val pop = remember { Animatable(0f) }
    LaunchedEffect(stickers) { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
    if (Garden.number(stickers) > 1) Text("Garden ${Garden.number(stickers)}", style = MaterialTheme.typography.titleMedium)
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(100f / Garden.HEIGHT).clip(RoundedCornerShape(24.dp)).clearAndSetSemantics { contentDescription = "Your garden, with ${counted(things.size, "thing")} in it" }) {
        val k = maxWidth / 100
        MeadowPicture(Modifier.matchParentSize())
        // From back to front, so that nobody stands behind something further away.
        things.withIndex().sortedBy { it.value.y }.forEach { (n, t) ->
            val size = k * t.size
            val at = Modifier.offset(k * t.x - size / 2, k * t.y - size).size(size).scale(if (n == things.lastIndex) pop.value.coerceAtLeast(0f) else 1f)
            if (t.prop != null) PropPicture(t.prop, at)
            else Box(at, contentAlignment = Alignment.BottomCenter) { Text(t.animal.orEmpty(), fontSize = with(LocalDensity.current) { (size * .8f).toSp() }) }
        }
    }
}

@Composable
fun StickerBookScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val content = remember { runCatching { Content.parse(context.assets.open("learning_journeys.json").bufferedReader().use { it.readText() }) }.getOrNull() }
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val stickers = remember { RewardBook(store).stickers(learner) }
    val levels = remember { MasteryTracker(store).all(learner) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("My garden and stickers", style = MaterialTheme.typography.titleLarge)
        }
        GardenView(stickers.size)
        MascotFeedback(if (stickers.isEmpty()) "Finish a lesson to win your first sticker. Then something grows in your garden!" else "You have ${counted(stickers.size, "sticker")}. Each one makes your garden grow. Gold ones mean you can do it all by yourself!")
        content?.journeys?.forEach { j ->
            Text("${j.emoji}  ${j.title}", style = MaterialTheme.typography.titleMedium)
            j.items.chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { it ->
                        val got = it.id in stickers
                        val gold = (levels[it.id]?.level ?: Mastery.INTRODUCED) >= Mastery.MASTERED
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                                .background(if (gold) Color(0xFFFFE082) else if (got) Color.White else Color(0xFFEFEFEF))
                                .semantics { contentDescription = "${it.name} sticker, " + if (gold) "gold" else if (got) "earned" else "not yet earned" },
                            contentAlignment = Alignment.Center,
                        ) { Text(if (got) it.emoji else "?", fontSize = if (got) 30.sp else 22.sp, color = if (got) Color.Unspecified else Color(0xFFBDBDBD)) }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
