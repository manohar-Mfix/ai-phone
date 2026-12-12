package com.aiphone.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiphone.launcher.Settings

/** The one "normal" screen: setup, plus a way out to the phone's own settings. */
@Composable
fun SettingsScreen(
    settings: Settings,
    onDone: () -> Unit,
    onNotificationAccess: () -> Unit,
    onChooseHome: () -> Unit,
    onPhoneSettings: () -> Unit,
) {
    var key by remember { mutableStateOf(settings.apiKey) }
    var model by remember { mutableStateOf(settings.model) }
    var speak by remember { mutableStateOf(settings.speakReplies) }
    var emergency by remember { mutableStateOf(settings.emergencyNumber) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Palette.Text, unfocusedTextColor = Palette.Text,
        focusedBorderColor = Palette.Accent, unfocusedBorderColor = Palette.Line,
        focusedLabelColor = Palette.Accent, unfocusedLabelColor = Palette.Muted,
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Ground)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", color = Palette.Text, fontSize = 28.sp, fontWeight = FontWeight.Medium)

        OutlinedTextField(key, { key = it }, label = { Text("Claude API key") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), colors = fieldColors, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(model, { model = it }, label = { Text("Model") }, singleLine = true,
            colors = fieldColors, modifier = Modifier.fillMaxWidth())
        Text("claude-opus-5-5 is the default. claude-haiku-5-5 replies faster and costs less.", color = Palette.Muted, fontSize = 13.sp)
        OutlinedTextField(emergency, { emergency = it }, label = { Text("Emergency number") }, singleLine = true,
            colors = fieldColors, modifier = Modifier.fillMaxWidth())

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Read replies aloud", color = Palette.Text, fontSize = 16.sp)
            Switch(checked = speak, onCheckedChange = { speak = it })
        }

        Button(
            onClick = {
                settings.apiKey = key; settings.model = model
                settings.speakReplies = speak; settings.emergencyNumber = emergency
                onDone()
            },
            colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent, contentColor = Palette.Ground),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }

        Text("Phone access", color = Palette.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        OutlinedButton(onClick = onNotificationAccess, modifier = Modifier.fillMaxWidth()) {
            Text("Allow reading WhatsApp and other notifications", color = Palette.Text)
        }
        OutlinedButton(onClick = onChooseHome, modifier = Modifier.fillMaxWidth()) {
            Text("Choose home screen (switch back to normal)", color = Palette.Text)
        }
        OutlinedButton(onClick = onPhoneSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Open phone settings", color = Palette.Text)
        }
        OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
            Text("Back", color = Palette.Text)
        }
    }
}
