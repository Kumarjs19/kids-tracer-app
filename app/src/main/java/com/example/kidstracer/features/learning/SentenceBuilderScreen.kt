@file:OptIn(ExperimentalLayoutApi::class)

package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.LessonStageIndicator
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.SoftCard
import com.example.kidstracer.ui.art.StoryArt
import com.example.kidstracer.ui.art.StoryStage
import com.example.kidstracer.ui.enters

/** Four pictures, and for each the child puts the words of its sentence in order. See [SentenceBuilder]. */
@Composable
fun SentenceBuilderScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val builder = remember { runCatching { SentenceBuilder.parse(context.assets.open("sentences.json").bufferedReader().use { it.readText() }) }.getOrNull() }
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val book = remember { SentenceBook(store) }
    val voice = rememberLessonVoice()
    var seed by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var at by rememberSaveable { mutableIntStateOf(0) }
    // One letter for each sentence: a when it was built alone at the first try, n when not.
    var answers by rememberSaveable { mutableStateOf("") }
    // The place before this round, so that the round stays the same when the screen turns.
    val tasks = rememberSaveable(seed) { (builder?.tasks(book.of(learner), seed, SentenceBuilder.today(seed)) ?: emptyList()).flatMap { listOf(it.text) + it.tiles.joinToString(" ") } }.chunked(2).map { (t, m) -> SentenceTask(t, m.split(' ')) }

    // Sentences the child built on an earlier day.
    val known = rememberSaveable(seed) { book.of(learner).built.keys.filter { s -> tasks.any { it.text == s } } }

    Column(
        Modifier.fillMaxSize().verticalScroll(remember(seed, at) { ScrollState(0) }).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            if (tasks.isNotEmpty()) LessonStageIndicator(tasks.map { "Build" } + "Done", at, Modifier.weight(1f))
        }
        when {
            builder == null || tasks.isEmpty() -> Text("The sentences could not be loaded.")
            at < tasks.size -> Column(Modifier.fillMaxWidth().enters("$seed $at"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (tasks[at].text in known) Text("🔁 You have seen this one before. Can you build it now?", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                BuildSentence("$seed $at", tasks[at], voice, onDone = { alone -> answers += if (alone) "a" else "n" }) {
                    voice.stopSpeaking()
                    if (at == tasks.lastIndex) book.save(learner, builder.after(book.of(learner), tasks, answers.map { it == 'a' }, SentenceBuilder.today()))
                    at++
                }
            }
            else -> {
                LaunchedEffect(seed, voice.ready) { voice.say("Well done! You built four sentences.") }
                MascotFeedback("You built ${tasks.size} sentences!", cheer = true)
                SoftCard { tasks.forEach { Text(it.text, fontSize = 22.sp, lineHeight = 32.sp) } }
                PrimaryActionButton("More sentences", { answers = ""; at = 0; seed = System.currentTimeMillis() }, Modifier.fillMaxWidth())
                TextButton(onClick = onBack) { Text("Stop here for today") }
            }
        }
    }
}

@Composable
private fun BuildSentence(id: String, task: SentenceTask, voice: LessonVoice, onDone: (Boolean) -> Unit, onNext: () -> Unit) {
    var picked by rememberSaveable(id) { mutableStateOf(listOf<Int>()) }
    var solved by rememberSaveable(id) { mutableStateOf(false) }
    var helped by rememberSaveable(id) { mutableStateOf(false) }
    var hint by rememberSaveable(id) { mutableStateOf("") }
    val picture = remember(id) { StoryArt.of(listOf(task.text)).first() }
    val ask = "Look at the picture. Tap the words to build the sentence."
    LaunchedEffect(id, voice.ready) { if (!solved && picked.isEmpty()) voice.say(ask) }

    fun add(i: Int) {
        if (solved || i in picked) return
        picked = picked + i
        if (picked.size < task.tiles.size) { voice.say(task.tiles[i].trimEnd('.')); return }
        val wrong = task.hint(picked)
        if (wrong == null) { solved = true; hint = ""; onDone(!helped); voice.say(task.text) }
        // The words that are right stay where they are.
        else { helped = true; hint = wrong; voice.say("Good try! $wrong"); picked = picked.take(task.rightSoFar(picked)) }
    }

    val words: @Composable () -> Unit = {
        Text("Build the sentence", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        // The line that the words go on. A tap takes a word back.
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(20.dp)).background(if (solved) Color(0xFFDFF5DC) else Color.White).border(2.dp, if (solved) Color(0xFF2E7D32) else Color(0xFFE0D6C8), RoundedCornerShape(20.dp)).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (picked.isEmpty()) Text("Tap the first word.", Modifier.padding(12.dp), style = MaterialTheme.typography.bodyLarge)
            picked.forEach { i -> WordTile(task.tiles[i], "Take back ${task.tiles[i]}", !solved) { picked = picked - i } }
        }
        if (!solved) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            task.tiles.forEachIndexed { i, w -> if (i !in picked) WordTile(w, w, true) { add(i) } }
        }
        if (solved) {
            MascotFeedback(if (helped) "✔ That's it! ${task.text}" else "⭐ Yes! ${task.text}", cheer = true)
            PrimaryActionButton("Next", onNext, Modifier.fillMaxWidth())
        } else {
            if (hint.isNotEmpty()) MascotFeedback("Good try! $hint", thinking = true)
            if (voice.ready && voice.soundOn) OutlinedButton(onClick = { helped = true; voice.say(task.text, slow = true) }) { Text("🔊 Hear the sentence") }
        }
    }
    val screen = LocalConfiguration.current
    // Held sideways, the picture stands beside the words. Above them it would push every word off the screen.
    if (picture != null && screen.screenWidthDp > screen.screenHeightDp) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        StoryStage(picture, Modifier.weight(0.7f))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { words() }
    } else {
        if (picture != null) StoryStage(picture, Modifier.widthIn(max = 420.dp))
        words()
    }
}

@Composable
private fun WordTile(word: String, says: String, enabled: Boolean, onTap: () -> Unit) = Box(
    Modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFE9A8)).border(2.dp, Color(0xFFD9BE6A), RoundedCornerShape(14.dp))
        .clickable(enabled = enabled, onClick = onTap).semantics { contentDescription = says }.padding(horizontal = 16.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
) { Text(word, fontSize = 26.sp, color = KidsColors.slate) }
