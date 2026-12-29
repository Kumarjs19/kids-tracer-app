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

@Composable
private fun Stepper(name: String, n: Int, range: IntRange, onChange: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    OutlinedButton(onClick = { onChange(n - 1) }, enabled = n > range.first, modifier = Modifier.size(56.dp), contentPadding = PaddingValues(0.dp)) { Text("−", fontSize = 26.sp) }
    Text("$name = $n", Modifier.widthIn(min = 90.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    OutlinedButton(onClick = { onChange(n + 1) }, enabled = n < range.last, modifier = Modifier.size(56.dp), contentPadding = PaddingValues(0.dp)) { Text("+", fontSize = 26.sp) }
}

/** (a + b)² = a² + b² + 2ab, seen: the child makes a and b longer, and the four parts always fill the square. */
@Composable
internal fun SquareLab() {
    var a by rememberSaveable { mutableIntStateOf(3) }
    var b by rememberSaveable { mutableIntStateOf(2) }
    val side = a + b
    FigureView(Figure(area = Area.square(a, b), spoken = "A square with sides of $a and $b, cut into four parts: ${a * a}, ${b * b}, ${a * b} and ${a * b} small squares"))
    Stepper("a", a, 1..5) { a = it }
    Stepper("b", b, 1..5) { b = it }
    SoftCard {
        Text("Whole square: $side × $side = ${side * side}", fontSize = 18.sp)
        Text("Parts: ${a * a} + ${b * b} + ${a * b} + ${a * b} = ${side * side}", fontSize = 18.sp)
        Text("Later you will write it like this: (a + b)² = a² + b² + 2ab", style = MaterialTheme.typography.bodyMedium)
    }
}

/** How steep: along and up can be changed, and the angle follows. */
@Composable
internal fun RampLab() {
    var along by rememberSaveable { mutableIntStateOf(4) }
    var up by rememberSaveable { mutableIntStateOf(2) }
    val r = Ramp(along, up)
    FigureView(Figure(ramps = listOf(r), spoken = "A ramp $along along and $up up"))
    Stepper("along", along, 1..6) { along = it }
    Stepper("up", up, 1..5) { up = it }
    SoftCard {
        Text(if (up == along) "Just as far up as along." else if (up > along) "More up than along: very steep." else "More along than up: not so steep.", fontSize = 18.sp)
        Text("The corner at the bottom is ${r.degrees} degrees wide.", style = MaterialTheme.typography.bodyMedium)
    }
}
