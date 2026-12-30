package com.example.kidstracer.ui

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What stands below the page and is always on the screen: what Tutu says, and the big buttons. */
internal class Foot {
    val said = mutableStateListOf<@Composable () -> Unit>()
    val buttons = mutableStateListOf<@Composable () -> Unit>()
}

internal val LocalFoot = staticCompositionLocalOf<Foot?> { null }

internal val LocalPageHeight = compositionLocalOf<Dp?> { null }

/** How high a page can be, without the status bar and the buttons of the phone. From Android 15 the screen height of the configuration has them in it. */
@Composable
internal fun pageHeight(): Dp = LocalPageHeight.current ?: LocalConfiguration.current.screenHeightDp.dp

/** Keeps the whole app clear of the status bar, the buttons, the camera hole and the keyboard. Android draws an app behind all of them. */
@Composable
fun InsideTheBars(content: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
    CompositionLocalProvider(LocalPageHeight provides maxHeight) { Box(Modifier.fillMaxSize().imePadding()) { content() } }
}

/** Puts [content] into the foot of the page. */
@Composable
internal fun Pinned(into: SnapshotListOf, content: @Composable () -> Unit) {
    val now by rememberUpdatedState(content)
    DisposableEffect(into) {
        val mine: @Composable () -> Unit = { now() }
        into.add(mine)
        onDispose { into.remove(mine) }
    }
}
internal typealias SnapshotListOf = MutableList<@Composable () -> Unit>

/** In here, buttons and Tutu's words stay in the page, for example where a page shows several things one below the other. */
@Composable
fun InPage(content: @Composable () -> Unit) = CompositionLocalProvider(LocalFoot provides null, content = content)

/**
 * A page that a child sees without scrolling, on every phone. The big button and what Tutu says stand at the bottom edge. The rest is
 * drawn a little smaller when it would not fit. On a phone held sideways they stand at the right edge instead, because height is what is missing there. Only a page that is much too long still scrolls, and its button stays in view.
 */
@Composable
fun FitPage(
    modifier: Modifier = Modifier, scroll: ScrollState = rememberScrollState(), gap: Dp = 10.dp, align: Alignment.Horizontal = Alignment.Start, content: @Composable ColumnScope.() -> Unit,
) {
    val foot = remember { Foot() }
    val large = LocalDensity.current.fontScale > 1.2f
    val fitter = remember(large) { Fitter(if (large) Fitter.SMALLEST_LARGE_TEXT else Fitter.SMALLEST) }
    var scale by remember { mutableFloatStateOf(1f) }
    var room by remember { mutableIntStateOf(0) }
    val high = pageHeight()
    val sideways = high < 480.dp && LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    // What is drawn smaller still answers to a finger as if it had its full size. The scale is read only when it is asked for: a new
    // object for each scale would compose the whole page again while the buttons below it are changing, and an old button stayed there.
    val touch = LocalViewConfiguration.current
    val roomy = remember(touch) { object : ViewConfiguration by touch { override val minimumTouchTargetSize get() = touch.minimumTouchTargetSize / scale } }

    @Composable fun Rest(m: Modifier) {
        CompositionLocalProvider(LocalFoot provides foot, LocalViewConfiguration provides roomy) {
            Column(
                m
                    .layout { m, c -> room = c.maxHeight; m.measure(c).let { p -> layout(p.width, p.height) { p.place(0, 0) } } }
                    .verticalScroll(scroll)
                    .layout { m, c ->
                        val s = scale
                        val wide = (c.maxWidth / s).roundToInt()
                        val p = m.measure(Constraints(minWidth = wide, maxWidth = wide))
                        scale = fitter.next(p.height, room, s)
                        // Never less high than the room: Android would put the page in the middle of it, and the way back would jump up and down.
                        layout(c.maxWidth, maxOf(ceil(p.height * s).toInt(), c.minHeight)) { p.placeWithLayer(0, 0) { scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, 0f) } }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(gap), content = content,
            )
        }
    }
    if (sideways) CompositionLocalProvider(LocalLayoutDirection provides if (Comfort.leftHanded) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        // Only the two sides change places. Inside them everything still goes from left to right.
        Row(modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Rest(Modifier.weight(1f).fillMaxHeight()); Below(foot, high, sideways, Modifier.width(230.dp).fillMaxHeight()) }
        }
    }
    else Column(modifier.fillMaxSize()) { Rest(Modifier.weight(1f).fillMaxWidth()); Below(foot, high, sideways, Modifier.fillMaxWidth()) }
}

/** The foot itself. The lists are read here and each entry has its own place, so that a new button never takes over an old one. */
@Composable
private fun Below(foot: Foot, high: Dp, sideways: Boolean, m: Modifier) {
    val said = foot.said.toList(); val buttons = foot.buttons.toList()
    if (said.isEmpty() && buttons.isEmpty()) return
    InPage {
        Column(m.background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
            // Long words of Tutu never push the button off the screen.
            if (said.isNotEmpty()) Column(Modifier.heightIn(max = high * if (sideways) 0.55f else if (high < 700.dp) 0.24f else 0.3f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { said.forEach { key(it) { it() } } }
            buttons.forEach { key(it) { it() } }
        }
    }
}

/** The answers of one question, next to each other when they are short. [button] draws answer number n. */
@Composable
fun Answers(options: List<String>, button: @Composable (Int, Modifier) -> Unit) {
    val columns = AnswerRows.columns(options, LocalDensity.current.fontScale)
    if (columns == 1) options.indices.forEach { button(it, Modifier) }
    else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.indices.chunked(columns).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { button(it, Modifier.weight(1f)) } } }
    }
}

/** For a phone held sideways: a page to write on, as high as the screen, and next to it what belongs to it. Left-handed children have the buttons on the left. */
@Composable
internal fun PageAndSide(page: @Composable BoxScope.() -> Unit, side: @Composable ColumnScope.() -> Unit) = Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val buttons = @Composable { Column(Modifier.width(250.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, content = side) }
    if (Comfort.leftHanded) buttons()
    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center, content = page)
    if (!Comfort.leftHanded) buttons()
}

/**
 * A page to play on, all of it on the screen. Upright the parts stand below each other. On a phone held sideways [picture] has one half
 * and the rest the other. [picture] is told which of the two it is.
 */
@Composable
fun PlayPage(head: @Composable ColumnScope.() -> Unit, picture: @Composable ColumnScope.(sideways: Boolean) -> Unit, rest: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    if (maxWidth < maxHeight || pageHeight() >= 480.dp) FitPage(align = Alignment.CenterHorizontally) { head(); picture(false); rest() }
    else Row(Modifier.fillMaxSize()) {
        val half = Modifier.weight(1f)
        val controls = @Composable { FitPage(half, align = Alignment.CenterHorizontally) { val page = this; InPage { page.head(); page.rest() } } }
        if (Comfort.leftHanded) controls()
        FitPage(half, align = Alignment.CenterHorizontally) { val page = this; InPage { page.picture(true) } }
        if (!Comfort.leftHanded) controls()
    }
}
