package com.example.kidstracer.features.learning

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.ui.AnswerButton
import com.example.kidstracer.ui.Answers
import com.example.kidstracer.ui.ChunkyButton
import com.example.kidstracer.ui.FitPage
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.Text
import kotlin.random.Random

/** Letter families: first choose a letter, then see it with all its signs, then put letter and sign together. See [KannadaFamilies]. */
@Composable
internal fun KannadaFamiliesScreen(finished: Set<String>, voice: LessonVoice, onBack: () -> Unit, onDone: (letter: String, right: Int, asked: Int) -> Unit) {
    var letter by rememberSaveable { mutableStateOf<String?>(null) }
    var seed by rememberSaveable { mutableLongStateOf(0L) }
    BackHandler { voice.stopSpeaking(); if (seed != 0L) seed = 0L else if (letter != null) letter = null else onBack() }
    val l = letter
    if (l == null) FitPage(gap = 8.dp) {
        TextButton(onClick = onBack) { Text("‹ Back") }
        Text("Letter families  ಗುಣಿತಾಕ್ಷರ", style = MaterialTheme.typography.headlineSmall)
        Text("Choose a letter. See how it changes with each sign.", style = MaterialTheme.typography.bodyLarge)
        Tiles(KannadaFamilies.letters.map { it to "" }, 5, { "Family of $it" + if (it in finished) ", done" else "" }, { if (it in finished) Color(0xFFDFF5DC) else Color.White }) { letter = it }
    }
    else if (seed == 0L) {
        val family = remember(l) { KannadaFamilies.of(l) }
        var at by rememberSaveable(l) { mutableIntStateOf(0) }
        val now = family[at]
        FitPage(gap = 10.dp, align = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { TextButton(onClick = { letter = null }) { Text("‹ Back") }; Text("The family of $l", style = MaterialTheme.typography.titleLarge) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(now.symbol, fontSize = 64.sp, lineHeight = 92.sp, fontWeight = FontWeight.Bold, color = KidsColors.slate)
                Text(if (now.sign.isEmpty()) now.roman else "$l  +  ◌${now.sign}  =  ${now.symbol}   ·   ${now.roman}", fontSize = 20.sp, lineHeight = 32.sp, color = KidsColors.slate)
            }
            Tiles(family.map { it.symbol to it.roman }, 5, { it }, { if (it == now.symbol) Color(0xFFFFE9A8) else Color.White }) { s -> at = family.indexOfFirst { it.symbol == s }; voice.sayKannada("", s) }
            // Not every phone has a Kannada voice, and the app's own clips have only some of these letters.
            if (family.any { !voice.canSayKannada(it.symbol) }) Text("This phone can only say some of these letters. A grown-up can read them with you.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            PrimaryActionButton("Put them together", { seed = System.currentTimeMillis() }, Modifier.fillMaxWidth())
        }
    } else Game(l, seed, voice, onBack = { seed = 0L }) { right, asked -> onDone(l, right, asked); seed = 0L; letter = null }
}

@Composable
private fun Tiles(tiles: List<Pair<String, String>>, columns: Int, name: (String) -> String, colour: (String) -> Color, onTap: (String) -> Unit) = tiles.chunked(columns).forEach { row ->
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        row.forEach { (s, below) ->
            ChunkyButton({ onTap(s) }, Modifier.weight(1f).semantics { contentDescription = name(s) }, face = colour(s), corner = 14.dp, side = 2.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s, fontSize = 24.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = KidsColors.slate)
                    if (below.isNotEmpty()) Text(below, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, softWrap = false, color = KidsColors.slate)
                }
            }
        }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun Game(letter: String, seed: Long, voice: LessonVoice, onBack: () -> Unit, onDone: (Int, Int) -> Unit) {
    val asked = remember(letter, seed) { KannadaFamilies.questions(letter, Random(seed)) }
    var at by rememberSaveable(seed) { mutableIntStateOf(0) }
    var firstTry by rememberSaveable(seed) { mutableIntStateOf(0) }
    var wrong by rememberSaveable(seed, at) { mutableStateOf(listOf<String>()) }
    var solved by rememberSaveable(seed, at) { mutableStateOf(false) }
    val q = asked[at]; val m = q.member
    LaunchedEffect(seed, at, voice.ready) { if (!solved) voice.say("Put the letter and the sign together. Which one is it?") }
    FitPage(gap = 14.dp, align = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { TextButton(onClick = onBack) { Text("‹ Back") }; Spacer(Modifier.weight(1f)); Text("${at + 1} of ${asked.size}") }
        Text("Put the letter and the sign together.", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$letter  +  ◌${m.sign}  =  ${if (solved) m.symbol else "?"}", fontSize = 40.sp, lineHeight = 64.sp, color = KidsColors.slate)
            Text(m.roman, style = MaterialTheme.typography.titleMedium)
        }
        Answers(q.options) { i, mod ->
            val o = q.options[i]
            key(at, i) {
                AnswerButton(o, {
                    if (!solved && o !in wrong) {
                        if (o == m.symbol) { solved = true; if (wrong.isEmpty()) firstTry++; voice.sayKannada("", o) } else { wrong = wrong + o; voice.say("Look at the sign once more.") }
                    }
                }, enabled = !solved && o !in wrong, right = solved && o == m.symbol, wrong = o in wrong, modifier = mod)
            }
        }
        if (solved) {
            MascotFeedback("⭐ Yes! ${m.symbol} is ${m.roman}.", cheer = true)
            PrimaryActionButton(if (at < asked.lastIndex) "Next one" else "Finish", { if (at < asked.lastIndex) at++ else onDone(firstTry, asked.size) }, Modifier.fillMaxWidth())
        } else if (wrong.isNotEmpty()) MascotFeedback("Look at the sign once more. Where does it stand, and is it short or long?", thinking = true)
    }
}
