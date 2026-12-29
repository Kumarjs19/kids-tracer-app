package com.example.kidstracer

import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.art.SubjectArt
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.animation.core.tween
import androidx.compose.animation.*
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import com.example.kidstracer.ui.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.art.Light
import com.example.kidstracer.ui.art.Owl
import com.example.kidstracer.ui.art.SceneBox
import com.example.kidstracer.ui.art.Scenery
import com.example.kidstracer.ui.art.TutuOwl
import com.example.kidstracer.features.mathteacher.ui.MathTeacherScreen
import com.example.kidstracer.features.voice.ui.VoiceQuizScreen
import com.example.kidstracer.features.worksheet.ui.WorksheetScreen
import com.example.kidstracer.features.worksheet.ui.WritingScreen
import com.example.kidstracer.features.abacus.AbacusScreen
import com.example.kidstracer.features.arithmetic.ArithmeticQuizScreen
import com.example.kidstracer.features.progress.DashboardScreen
import com.example.kidstracer.features.accounts.Fresh
import com.example.kidstracer.features.accounts.MyAssignmentsScreen
import com.example.kidstracer.features.accounts.TeacherDeskScreen
import com.example.kidstracer.features.accounts.WorkPdf
import com.example.kidstracer.features.learning.CheckUpScreen
import com.example.kidstracer.features.learning.LearnScreen
import com.example.kidstracer.features.learning.NextUp
import com.example.kidstracer.features.learning.NextUpCard
import com.example.kidstracer.features.learning.RecordSoundsScreen
import com.example.kidstracer.features.learning.StartCheckScreen
import com.example.kidstracer.features.learning.KannadaScreen
import com.example.kidstracer.features.learning.StoryShelfScreen
import com.example.kidstracer.features.learning.SentenceBuilderScreen
import com.example.kidstracer.features.learning.WordLadderScreen
import com.example.kidstracer.features.learning.ColouringScreen
import com.example.kidstracer.features.learning.CraftsScreen
import com.example.kidstracer.features.learning.StickerBookScreen
import com.example.kidstracer.features.sketch.FreeTraceScreen
import com.example.kidstracer.features.progress.StudentChip
import com.example.kidstracer.features.progress.rememberProgressRepository
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

private enum class Screen { HOME, VOICE_QUIZ, MATH_TEACHER, WORKSHEETS, ARITHMETIC, ABACUS, DASHBOARD, MY_WORK, TEACHER_DESK, FREE_TRACE, LEARN, STICKERS, RECORD_SOUNDS, START_CHECK, CHECK_UP, SHELF, KANNADA, WORDS, SENTENCES, COLOURING, CRAFTS, WRITING }

/**
 * TEMPORARY entry point while the real app navigation does not exist yet.
 * Both voice experiments are reachable from here; nothing else is wired.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The same on every Android version: the app's own colour behind the bars, with dark signs on it.
        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)).let { enableEdgeToEdge(it, it) }
        // Copies of papers that were shared a day ago or longer.
        if (savedInstanceState == null) kotlin.concurrent.thread { runCatching { WorkPdf.clear(applicationContext, WorkPdf.KEEP_MS) } }
        setContent {
            KidsTheme {
                Surface(color = MaterialTheme.colorScheme.background) { InsideTheBars {
                    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
                    var startJourney by rememberSaveable { mutableStateOf<String?>(null) }
                    var startItem by rememberSaveable { mutableStateOf<String?>(null) }
                    var startPath by rememberSaveable { mutableStateOf<String?>(null) }
                    var startRevision by rememberSaveable { mutableStateOf(false) }
                    // Back goes to the screen that opened this one. Screens with pages of their own take the press first.
                    var under by rememberSaveable { mutableStateOf(listOf<String>()) }
                    val kept = rememberSaveableStateHolder()
                    fun open(next: Screen) { under = under + screen.name; screen = next }
                    fun back() {
                        // A screen that is left is forgotten, so the parents' page asks for its PIN again. The one under it is as it was.
                        val left = screen
                        screen = Screen.valueOf(under.lastOrNull() ?: Screen.HOME.name); under = under.dropLast(1)
                        kept.removeState(left.name)
                    }
                    BackHandler(enabled = screen != Screen.HOME) { back() }
                    AnimatedContent(
                        targetState = screen, label = "screen",
                        transitionSpec = {
                            val side = if (targetState == Screen.HOME) -1 else 1
                            (slideInHorizontally(tween(260)) { side * it / 5 } + fadeIn(tween(260))) togetherWith (slideOutHorizontally(tween(200)) { -side * it / 8 } + fadeOut(tween(160)))
                        },
                    ) { shown -> kept.SaveableStateProvider(shown.name) { when (shown) {
                        Screen.HOME -> Home(
                            onLearn = { path -> startPath = path; startJourney = null; startItem = null; startRevision = false; open(Screen.LEARN) },
                            onStart = { startPath = null; startJourney = it.journey.id; startItem = it.item.id; startRevision = it.revision; open(Screen.LEARN) },
                            onKannada = { open(Screen.KANNADA) },
                            onStickers = { open(Screen.STICKERS) },
                            onCheck = { open(Screen.START_CHECK) },
                            onCheckUp = { open(Screen.CHECK_UP) },
                            onTeacher = { open(Screen.MATH_TEACHER) },
                            onWriting = { open(Screen.WRITING) },
                            onArithmetic = { open(Screen.ARITHMETIC) },
                            onAbacus = { open(Screen.ABACUS) },
                            onDashboard = { open(Screen.DASHBOARD) },
                            onMyWork = { open(Screen.MY_WORK) },
                            onTeacherDesk = { open(Screen.TEACHER_DESK) },
                            onFreeTrace = { open(Screen.FREE_TRACE) },
                            onColouring = { open(Screen.COLOURING) },
                            onCrafts = { open(Screen.CRAFTS) },
                        )
                        Screen.VOICE_QUIZ -> VoiceQuizScreen(onBack = ::back)
                        Screen.MATH_TEACHER -> MathTeacherScreen(onBack = ::back)
                        Screen.WORKSHEETS -> WorksheetScreen(onBack = ::back)
                        Screen.WRITING -> WritingScreen(onBack = ::back, onWorksheets = { open(Screen.WORKSHEETS) })
                        Screen.ARITHMETIC -> ArithmeticQuizScreen(onBack = ::back)
                        Screen.ABACUS -> AbacusScreen(onBack = ::back)
                        Screen.DASHBOARD -> DashboardScreen(onBack = ::back, onVoiceTest = { open(Screen.VOICE_QUIZ) }, onRecordSounds = { open(Screen.RECORD_SOUNDS) })
                        Screen.RECORD_SOUNDS -> RecordSoundsScreen(onBack = ::back)
                        Screen.MY_WORK -> MyAssignmentsScreen(onBack = ::back)
                        Screen.TEACHER_DESK -> TeacherDeskScreen(onBack = ::back)
                        Screen.FREE_TRACE -> FreeTraceScreen(onBack = ::back)
                        Screen.LEARN -> LearnScreen(onBack = ::back, startJourney = startJourney, startItem = startItem, startRevision = startRevision, path = startPath, onCheck = { open(Screen.START_CHECK) }, onShelf = { open(Screen.SHELF) }, onWords = { open(Screen.WORDS) }, onSentences = { open(Screen.SENTENCES) })
                        Screen.KANNADA -> KannadaScreen(onBack = ::back)
                        Screen.SHELF -> StoryShelfScreen(onBack = ::back)
                        Screen.WORDS -> WordLadderScreen(onBack = ::back)
                        Screen.SENTENCES -> SentenceBuilderScreen(onBack = ::back)
                        Screen.COLOURING -> ColouringScreen(onBack = ::back)
                        Screen.CRAFTS -> CraftsScreen(onBack = ::back)
                        Screen.CHECK_UP -> CheckUpScreen(onBack = ::back)
                        Screen.START_CHECK -> StartCheckScreen(onBack = ::back)
                        Screen.STICKERS -> StickerBookScreen(onBack = ::back)
                    } } }
                } }
            }
        }
    }
}

@Composable
private fun Home(
    /** With the id of a path, or null for every lesson. */
    onLearn: (String?) -> Unit,
    onStart: (NextUp.Pick) -> Unit,
    onKannada: () -> Unit,
    onStickers: () -> Unit,
    onCheck: () -> Unit,
    onCheckUp: () -> Unit,
    onTeacher: () -> Unit,
    onWriting: () -> Unit,
    onArithmetic: () -> Unit,
    onAbacus: () -> Unit,
    onDashboard: () -> Unit,
    onMyWork: () -> Unit,
    onTeacherDesk: () -> Unit,
    onFreeTrace: () -> Unit,
    onColouring: () -> Unit,
    onCrafts: () -> Unit,
) {
    val repo = rememberProgressRepository()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // The app follows the clock: in the evening the sun goes down, and at night the lamps are on.
        fun lightNow() = Light.at(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY))
        var light by remember { mutableStateOf(lightNow()) }
        val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val look = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) light = lightNow() }
            owner.lifecycle.addObserver(look); onDispose { owner.lifecycle.removeObserver(look) }
        }
        val title = if (light.dark) Color.White else KidsColors.slate
        SceneBox(Scenery.Place.HOME, 230.dp, clouds = false, light = light) {
            Column(Modifier.align(Alignment.TopCenter).padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Kids Tracer", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = title)
                Text("Learn. Trace. Explore. Grow.", style = MaterialTheme.typography.titleMedium, color = title)
            }
            TutuOwl(if (light.dark) Owl.Mood.SLEEPY else Owl.Mood.HAPPY, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).size(118.dp), playful = true)
        }
        // Rebuild the card when another child is chosen, so nobody sees someone else's next lesson or stickers.
        var childChanges by remember { mutableIntStateOf(0) }
        StudentChip(repo, onChanged = { childChanges++ })
        key(childChanges) { NextUpCard(onStart = onStart, onCheck = onCheck, onCheckUp = onCheckUp, onStickers = onStickers) }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val fresh by produceState(Fresh(), childChanges) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Fresh.of(com.example.kidstracer.features.mathteacher.data.SharedPrefsStore(ctx), repo.current(), repo.students(), System.currentTimeMillis()) }.getOrDefault(Fresh()) } }
        fun new(n: Int) = if (n > 0) "  🔔 $n" else ""
        val gap = Arrangement.spacedBy(14.dp)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = gap) {
            PictureCard(SubjectArt.Topic.READING, "Reading", "Letters, words, stories", Color(0xFFFFE9A8), Modifier.weight(1f).fillMaxHeight()) { onLearn("reading") }
            PictureCard(SubjectArt.Topic.MATHS, "Maths", "Numbers & sums", Color(0xFFCDEFCB), Modifier.weight(1f).fillMaxHeight()) { onLearn("maths") }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = gap) {
            PictureCard(SubjectArt.Topic.SHAPES, "Shapes", "Geometry & algebra", Color(0xFFFFD6C7), Modifier.weight(1f).fillMaxHeight()) { onLearn("shapes") }
            PictureCard(SubjectArt.Topic.SCIENCE, "Science", "Sort & try things", Color(0xFFC9E6FA), Modifier.weight(1f).fillMaxHeight()) { onLearn("science") }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = gap) {
            PictureCard(SubjectArt.Topic.WRITING, "Writing", "From lines to sentences", Color(0xFFF6E3C5), Modifier.weight(1f).fillMaxHeight(), onWriting)
            PictureCard(SubjectArt.Topic.CREATIVITY, "Drawing", "Trace a picture", Color(0xFFE5D4F8), Modifier.weight(1f).fillMaxHeight(), onFreeTrace)
        }
        PictureCard(SubjectArt.Topic.KANNADA, "Kannada  ಕನ್ನಡ", "Letters, words, numbers", Color(0xFFF9D3DF), Modifier.fillMaxWidth(), onKannada)
        SoftCard(onClick = onColouring) { Text("🎨  Colouring", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onCrafts) { Text("✂️  Make something", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = { onLearn(null) }) { Text("📖  All lessons", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onMyWork) { Text("📚  My assignments${new(fresh.student)}", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onArithmetic) { Text("🎤  Maths quiz by voice", style = MaterialTheme.typography.titleMedium) }
        SoftCard(onClick = onAbacus) { Text("🧮  Abacus", style = MaterialTheme.typography.titleMedium) }
        // Closed at first, so that the page belongs to the child.
        var grownUps by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { grownUps = !grownUps }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(if (grownUps) "👪  For grown-ups  ▴" else "👪  For grown-ups${new(fresh.parent + fresh.teacher)}  ▾", style = MaterialTheme.typography.titleMedium) }
        if (grownUps) {
            SoftCard(onClick = onDashboard) { Text("📊  Parent dashboard${new(fresh.parent)}", style = MaterialTheme.typography.titleMedium) }
            SoftCard(onClick = onTeacherDesk) { Text("🎓  Teacher desk (assign & review)${new(fresh.teacher)}", style = MaterialTheme.typography.titleMedium) }
            SoftCard(onClick = onTeacher) { Text("🎓  Ask the Maths Teacher (AI)", style = MaterialTheme.typography.titleMedium) }
        }
    }
}
