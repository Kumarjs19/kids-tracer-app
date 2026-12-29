package com.example.kidstracer.features.mathteacher.ui

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.example.kidstracer.features.common.GrownUpGate
import com.example.kidstracer.features.mathteacher.data.ParentPin
import com.example.kidstracer.features.mathteacher.data.UsageLimiter
import com.example.kidstracer.features.mathteacher.data.MathTeacherApi

/** PIN-protected parent settings: daily question limit, usage reset and server address. */
@Composable
fun ParentControlsDialog(
    pin: ParentPin,
    limiter: UsageLimiter,
    api: MathTeacherApi,
    onChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    var unlocked by remember { mutableStateOf(false) }
    var entry by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val settingPin = !pin.isSet()
    var adult by remember { mutableStateOf(!settingPin) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            if (!adult) Unit
            else if (!unlocked) {
                TextButton(onClick = {
                    if (settingPin) {
                        if (pin.set(entry)) { unlocked = true; error = "" } else error = "Use exactly 4 digits."
                    } else {
                        val wait = pin.lockedForMs()
                        if (wait > 0) error = "Too many tries. Wait ${wait / 60000 + 1} min."
                        else if (pin.verify(entry)) { unlocked = true; error = "" }
                        else error = if (pin.lockedForMs() > 0) "Too many tries. Locked for 5 minutes." else "Wrong PIN."
                    }
                    entry = ""
                }) { Text(if (settingPin) "Set PIN" else "Unlock") }
            } else TextButton(onClick = onDismiss) { Text("Done") }
        },
        dismissButton = { if (!unlocked) TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("For parents") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!adult) GrownUpGate("To choose the parent PIN, answer this first.") { adult = true }
                else if (!unlocked) {
                    Text(if (settingPin) "Choose a 4-digit PIN to protect these settings." else "Enter your PIN.")
                    OutlinedTextField(
                        value = entry, onValueChange = { if (it.length <= 4) entry = it.filter(Char::isDigit) },
                        label = { Text("PIN") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                } else {
                    var limit by remember { mutableStateOf(limiter.dailyLimit) }
                    var url by remember { mutableStateOf(api.baseUrl) }
                    Text("Questions per day: $limit   (used today: ${limiter.used})")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { limit = (limit - 5).coerceAtLeast(0); limiter.dailyLimit = limit; onChanged() }) { Text("−5") }
                        OutlinedButton(onClick = { limit = (limit - 1).coerceAtLeast(0); limiter.dailyLimit = limit; onChanged() }) { Text("−1") }
                        OutlinedButton(onClick = { limit = (limit + 1).coerceAtMost(UsageLimiter.MAX_LIMIT); limiter.dailyLimit = limit; onChanged() }) { Text("+1") }
                        OutlinedButton(onClick = { limit = (limit + 5).coerceAtMost(UsageLimiter.MAX_LIMIT); limiter.dailyLimit = limit; onChanged() }) { Text("+5") }
                    }
                    Text("Set to 0 to switch the maths teacher off.", style = MaterialTheme.typography.labelMedium)
                    OutlinedButton(onClick = { limiter.resetToday(); onChanged() }) { Text("Reset today's count") }
                    OutlinedTextField(
                        value = url, onValueChange = { url = it; api.baseUrl = it },
                        label = { Text("Maths server address") }, singleLine = true,
                    )
                }
            }
        },
    )
}
