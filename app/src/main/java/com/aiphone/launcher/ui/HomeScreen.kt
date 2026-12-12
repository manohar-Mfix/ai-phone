package com.aiphone.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiphone.launcher.UiState
import com.aiphone.launcher.brain.Card
import com.aiphone.launcher.brain.ConfirmRequest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

object Palette {
    val Ground = Color(0xFF0E0E10)
    val Surface = Color(0xFF18181A)
    val Line = Color(0xFF2E2D2A)
    val Text = Color(0xFFF4F1EA)
    val Muted = Color(0xFFA8A49C)
    val Accent = Color(0xFFF2B33D)
    val AccentDeep = Color(0xFF2A2213)
    val Danger = Color(0xFFD9483B)
}

@Composable
fun HomeScreen(
    state: UiState,
    onMic: () -> Unit,
    onSend: (String) -> Unit,
    onConfirm: (Boolean) -> Unit,
    onClear: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val active = state.lines.isNotEmpty() || state.card != null || state.pending != null
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Ground)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Clock(big = !active, onLongPress = onOpenSettings)

        if (!active) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                MicButton(listening = state.listening, size = 132, onClick = onMic)
                Spacer(Modifier.height(28.dp))
                Text(
                    if (state.listening) state.partial.ifEmpty { "Listening…" } else "What would you like to do?",
                    color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(8.dp))
                Text(state.hint ?: "Try “Call Mum” or “Any new messages?”", color = Palette.Muted, fontSize = 15.sp)
            }
        } else {
            Conversation(state, onConfirm, Modifier.weight(1f))
            Text(
                "Say “done” or tap here to clear",
                color = Palette.Muted, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).clickable(onClick = onClear).padding(12.dp),
            )
        }

        InputBar(showMic = active, listening = state.listening, onMic = onMic, onSend = onSend)
    }
}

@Composable
private fun Clock(big: Boolean, onLongPress: () -> Unit) {
    val now by produceState(Date()) {
        while (true) {
            value = Date(); delay(10_000)
        }
    }
    Column(
        Modifier
            .pointerInput(Unit) { detectTapGestures(onLongPress = { onLongPress() }) }
            .semantics { contentDescription = "Clock. Press and hold for settings." }
            .padding(top = if (big) 40.dp else 0.dp)
    ) {
        Text(
            SimpleDateFormat("HH:mm", Locale.UK).format(now),
            color = Palette.Text, fontSize = if (big) 64.sp else 28.sp, fontWeight = FontWeight.Normal,
        )
        Text(SimpleDateFormat("EEEE d MMMM", Locale.UK).format(now), color = Palette.Muted, fontSize = 16.sp)
    }
}

@Composable
private fun Conversation(state: UiState, onConfirm: (Boolean) -> Unit, modifier: Modifier) {
    val list = rememberLazyListState()
    val count = state.lines.size + listOfNotNull(state.card, state.pending).size + (if (state.thinking) 1 else 0)
    LaunchedEffect(count) { if (count > 0) list.animateScrollToItem(count - 1) }

    LazyColumn(modifier.fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items(state.lines) { line ->
            if (line.fromUser) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Text(
                        line.text, color = Palette.Text, fontSize = 17.sp,
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .background(Palette.AccentDeep, RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            } else {
                Text(line.text, color = Color(0xFFD8D4CC), fontSize = 17.sp, lineHeight = 24.sp)
            }
        }
        state.card?.let { card -> item { CardView(card) } }
        state.pending?.let { req -> item { ConfirmView(req, onConfirm) } }
        if (state.thinking) item { Text("…", color = Palette.Accent, fontSize = 28.sp) }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Palette.Surface, RoundedCornerShape(20.dp))
            .border(1.dp, Palette.Line, RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
private fun CardView(card: Card) = Panel {
    when (card) {
        is Card.Calling -> {
            Text("Calling", color = Palette.Muted, fontSize = 13.sp)
            Text(card.contact.name, color = Palette.Text, fontSize = 26.sp, fontWeight = FontWeight.Medium)
            Text(listOf(card.contact.label, card.contact.number).filter { it.isNotBlank() }.joinToString(" · "), color = Palette.Muted, fontSize = 15.sp)
        }
        is Card.Messages -> {
            Text(card.title.uppercase(), color = Palette.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (card.messages.isEmpty()) Text("Nothing new.", color = Palette.Text, fontSize = 16.sp)
            card.messages.forEach { m ->
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(m.sender, color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(SimpleDateFormat("HH:mm", Locale.UK).format(Date(m.timeMillis)), color = Palette.Muted, fontSize = 13.sp)
                    }
                    Text(m.text, color = Color(0xFFD8D4CC), fontSize = 15.sp)
                    Text(m.app, color = Palette.Muted, fontSize = 13.sp)
                }
            }
        }
        is Card.Info -> {
            Text(card.title, color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            if (card.detail.isNotBlank()) Text(card.detail, color = Palette.Muted, fontSize = 15.sp)
        }
    }
}

@Composable
private fun ConfirmView(req: ConfirmRequest, onConfirm: (Boolean) -> Unit) = Panel {
    Text(req.title, color = Palette.Muted, fontSize = 14.sp)
    Text(req.recipient, color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Text(req.body, color = Palette.Text, fontSize = 17.sp, lineHeight = 24.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = { onConfirm(true) },
            colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent, contentColor = Palette.Ground),
            modifier = Modifier.weight(1f).height(52.dp),
        ) { Text(req.confirmLabel, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        OutlinedButton(onClick = { onConfirm(false) }, modifier = Modifier.weight(1f).height(52.dp)) {
            Text("Cancel", color = Palette.Text, fontSize = 16.sp)
        }
    }
    Text("Or just say “send” or “cancel”.", color = Palette.Muted, fontSize = 13.sp)
}

@Composable
private fun MicButton(listening: Boolean, size: Int, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size.dp)
            .background(if (listening) Palette.Accent else Palette.AccentDeep, CircleShape)
            .border(1.dp, Palette.Accent, CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = if (listening) "Stop listening" else "Tap to talk" },
        contentAlignment = Alignment.Center,
    ) {
        Text(if (listening) "■" else "Talk", color = if (listening) Palette.Ground else Palette.Accent, fontSize = (size / 6).sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun InputBar(showMic: Boolean, listening: Boolean, onMic: () -> Unit, onSend: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val send = { if (text.isNotBlank()) { onSend(text); text = "" } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showMic) MicButton(listening = listening, size = 52, onClick = onMic)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text("Or type here…", color = Palette.Muted) },
            singleLine = true,
            shape = RoundedCornerShape(26.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Palette.Text, unfocusedTextColor = Palette.Text,
                focusedBorderColor = Palette.Accent, unfocusedBorderColor = Palette.Line,
                focusedContainerColor = Palette.Surface, unfocusedContainerColor = Palette.Surface,
                cursorColor = Palette.Accent,
            ),
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = { send() },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent, contentColor = Palette.Ground),
            modifier = Modifier.size(52.dp).semantics { contentDescription = "Send" },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        ) { Text("→", fontSize = 22.sp) }
    }
}
