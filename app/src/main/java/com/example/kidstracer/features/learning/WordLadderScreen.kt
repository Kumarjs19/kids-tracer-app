@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.SoftCard
import com.example.kidstracer.ui.counted

/** Six words that the child has not met yet, on a level that fits. See [WordLadder]. */
@Composable
fun WordLadderScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val ladder = remember { runCatching { WordLadder.parse(context.assets.open("word_ladder.json").bufferedReader().use { it.readText() }) }.getOrNull() }
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val book = remember { LadderBook(store) }
    var start by rememberSaveable { mutableIntStateOf(WordLadder.start(MasteryTracker(store).all(learner))) }
    // How many words of this round were asked before the child came back to it.
    var skip by rememberSaveable { mutableIntStateOf(0) }
    val voice = rememberLessonVoice()
    var place by remember { mutableStateOf(book.of(learner)) }
    // 0 is the first page, 1 the words and 2 the end.
    var page by rememberSaveable { mutableIntStateOf(0) }
    var seed by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    // One letter for each word: a when it was read alone, n when not.
    var answers by rememberSaveable { mutableStateOf("") }
    var ended by rememberSaveable { mutableStateOf("") }

    fun begin() { seed = System.currentTimeMillis(); answers = ""; skip = 0; book.keepOpen(learner, null); page = 1 }
    fun finish(tasks: List<LadderTask>) {
        voice.stopSpeaking()
        val alone = tasks.indices.map { answers.getOrNull(it) == 'a' }
        place = ladder!!.after(place, tasks.map { it.word }, alone, System.currentTimeMillis(), start); book.save(learner, place); book.keepOpen(learner, null)
        ended = tasks.joinToString("\n") { "${it.word.word}  ${it.word.emoji}" }; page = 2
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("New words", style = MaterialTheme.typography.titleLarge)
        }
        if (ladder == null) Text("The words could not be loaded.")
        else if (page == 0) {
            val level = ladder.levelOf(place, start); val now = ladder.levels[level - 1]
            LaunchedEffect(level, voice.ready) { voice.say("${now.title}. ${now.hint}") }
            Text("How hard should the words be?", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Reach.values().forEach { r -> FilterChip(selected = place.reach == r, onClick = { place = place.copy(reach = r, hard = false); book.save(learner, place); book.keepOpen(learner, null) }, label = { Text(r.label, fontSize = 18.sp) }, modifier = Modifier.heightIn(min = 48.dp)) }
            }
            SoftCard {
                Text("Level $level of ${ladder.levels.size}: ${now.title}", style = MaterialTheme.typography.titleLarge)
                Text(now.hint)
                val left = now.words.count { it.word !in place.words }
                Text(if (left > 0) "${counted(left, "new word")} on this level." else "You have met every word on this level.", style = MaterialTheme.typography.bodyMedium)
            }
            val left = remember(place) { book.open(learner) }
            if (left != null) {
                PrimaryActionButton("Go on: ${left.answers.length} of ${WordLadder.ROUND} words done", {
                    seed = left.seed; start = left.start; answers = left.answers; skip = left.answers.length
                    if (skip >= WordLadder.ROUND) finish(ladder.tasks(place, seed, start)) else page = 1
                }, Modifier.fillMaxWidth())
                OutlinedButton(onClick = ::begin, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Start with other words") }
            } else PrimaryActionButton("Start", ::begin, Modifier.fillMaxWidth())
            if (place.words.isNotEmpty()) Text("You have read ${counted(place.alone, "word")} on your own.", textAlign = TextAlign.Center)
        } else if (page == 1) {
            val tasks = remember(seed) { ladder.tasks(place, seed, start) }
            val now = tasks.drop(skip)
            // Each answer is kept at once, so that a round can go on after the app was closed.
            ChoiceParts("words $seed $skip", now.map { it.question }, { now[it].question.hint }, voice, {}, { _, right, helped -> answers += if (right && !helped) "a" else "n"; book.keepOpen(learner, OpenRound(seed, start, answers)) }, before = skip) { finish(tasks) }
        } else {
            LaunchedEffect(seed, voice.ready) { voice.say("Well done! You read six words.") }
            MascotFeedback("You read ${WordLadder.ROUND} words!", cheer = true)
            SoftCard { ended.lines().forEach { Text(it, fontSize = 24.sp, lineHeight = 34.sp) } }
            Text("Next: ${ladder.levels[ladder.levelOf(place, start) - 1].title}", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            PrimaryActionButton("More new words", ::begin, Modifier.fillMaxWidth())
            OutlinedButton(onClick = { page = 0 }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Choose how hard") }
            TextButton(onClick = onBack) { Text("Stop here for today") }
        }
    }
}
