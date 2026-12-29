package com.example.kidstracer.features.voice.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.voice.data.OnlineVoice
import com.example.kidstracer.ui.Text

/** The grown-up's choice about the internet and children's voices. It belongs only on pages behind the PIN. */
@Composable
fun OnlineVoiceSwitch() {
    val ctx = LocalContext.current
    val voice = remember { OnlineVoice(SharedPrefsStore(ctx)) }
    var on by remember { mutableStateOf(voice.allowed) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Switch) { voice.allowed = it; on = it },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Switch(checked = on, onCheckedChange = null)
        Text(
            if (on) "Online listening is on. When this phone cannot understand a child by itself, its speech app may send the voice over the internet, for example to Google or Samsung."
            else "Online listening is off. Children's voices stay on this phone. If speaking does not work here, you can switch it on: the phone's speech app may then send the voice over the internet, for example to Google or Samsung.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
