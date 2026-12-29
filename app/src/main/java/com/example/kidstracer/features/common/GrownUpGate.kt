package com.example.kidstracer.features.common

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.kidstracer.features.mathteacher.data.GrownUpCheck

/** Asks a sum before something only an adult should do. A wrong answer brings a new sum. */
@Composable
fun GrownUpGate(why: String, onPassed: () -> Unit) {
    var check by remember { mutableStateOf(GrownUpCheck.next()) }
    var answer by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("A grown-up needs to do this")
        Text(why, style = MaterialTheme.typography.bodyMedium)
        Text(check.question, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = answer, onValueChange = { answer = it.filter(Char::isDigit).take(4) }, label = { Text("Answer") },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        if (wrong) Text("Not quite. Here is another one.", color = MaterialTheme.colorScheme.error)
        Button(enabled = answer.isNotEmpty(), onClick = {
            if (check.passes(answer)) onPassed() else { wrong = true; check = GrownUpCheck.next(); answer = "" }
        }) { Text("Continue") }
    }
}
