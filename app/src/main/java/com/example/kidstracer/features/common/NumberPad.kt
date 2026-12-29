package com.example.kidstracer.features.common

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Big on-screen keypad. Children can always answer by typing, so a flaky microphone
 * or speech recogniser never blocks practice.
 */
@Composable
fun NumberPad(
    enabled: Boolean = true,
    onDigit: (Int) -> Unit,
    onBackspace: () -> Unit,
    onOk: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { d -> Key(d.toString(), Modifier.weight(1f), enabled, { onDigit(d) }) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Key("⌫", Modifier.weight(1f), enabled, onBackspace)
            Key("0", Modifier.weight(1f), enabled, { onDigit(0) })
            Key("OK", Modifier.weight(1f), enabled, onOk, primary = true)
        }
    }
}

@Composable
private fun Key(label: String, modifier: Modifier, enabled: Boolean, onClick: () -> Unit, primary: Boolean = false) {
    val m = modifier.height(56.dp)
    if (primary) Button(onClick = onClick, enabled = enabled, modifier = m) { Text(label, fontSize = 22.sp) }
    else OutlinedButton(onClick = onClick, enabled = enabled, modifier = m) { Text(label, fontSize = 22.sp) }
}

/** Little helper so call sites read well. */
@Composable
fun CenteredColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, content = content)
