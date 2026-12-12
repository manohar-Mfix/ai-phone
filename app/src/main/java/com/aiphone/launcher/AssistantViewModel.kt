package com.aiphone.launcher

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aiphone.launcher.actions.AndroidPhoneActions
import com.aiphone.launcher.actions.AssistantUi
import com.aiphone.launcher.brain.Brain
import com.aiphone.launcher.brain.Card
import com.aiphone.launcher.brain.ConfirmRequest
import com.aiphone.launcher.voice.Speaker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatLine(val fromUser: Boolean, val text: String)

data class UiState(
    val lines: List<ChatLine> = emptyList(),
    val card: Card? = null,
    val pending: ConfirmRequest? = null,
    val listening: Boolean = false,
    val partial: String = "",
    val thinking: Boolean = false,
    val hint: String? = null,
)

class AssistantViewModel(app: Application) : AndroidViewModel(app), AssistantUi {

    val settings = Settings(app)
    private val speaker = Speaker(app)
    private val actions = AndroidPhoneActions(app, this)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private var brain: Brain? = null
    private var pendingAnswer: CompletableDeferred<Boolean>? = null
    private var job: Job? = null

    val needsSetup: Boolean get() = settings.apiKey.isBlank()

    /** Call after the settings change, so the next request uses the new key or model. */
    fun reloadSettings() {
        brain = null
    }

    fun submit(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        speaker.stop()

        // A pending "Send this?" card: treat the answer as yes or no.
        pendingAnswer?.let { answer ->
            addLine(ChatLine(true, text))
            answer.complete(YES.containsMatchIn(text.lowercase()))
            return
        }

        if (DONE.matches(text.lowercase())) {
            clear()
            return
        }

        // Emergencies never wait for the AI or the internet.
        if (EMERGENCY.containsMatchIn(text.lowercase())) {
            addLine(ChatLine(true, text))
            reply("Opening the emergency dialler.")
            getApplication<Application>().startActivity(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:${settings.emergencyNumber}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }

        if (needsSetup) {
            _state.update { it.copy(hint = "Add your Claude API key first: press and hold the clock.") }
            return
        }

        addLine(ChatLine(true, text))
        _state.update { it.copy(thinking = true, hint = null) }
        job = viewModelScope.launch {
            val answer = try {
                currentBrain().handle(text)
            } catch (e: Exception) {
                "Sorry, I couldn't reach the internet. Please try again."
            }
            _state.update { it.copy(thinking = false) }
            reply(answer)
        }
    }

    fun answerConfirmation(yes: Boolean) {
        addLine(ChatLine(true, if (yes) "Yes" else "No"))
        pendingAnswer?.complete(yes)
    }

    fun clear() {
        job?.cancel()
        pendingAnswer?.complete(false)
        pendingAnswer = null
        brain?.reset()
        speaker.stop()
        _state.value = UiState()
    }

    fun setListening(listening: Boolean, error: String? = null) {
        _state.update { it.copy(listening = listening, partial = "", hint = error ?: it.hint) }
    }

    fun setPartial(text: String) = _state.update { it.copy(partial = text) }

    // ---- AssistantUi: called by the phone actions while the brain works ----

    override fun show(card: Card) {
        _state.update { it.copy(card = card) }
    }

    override suspend fun confirm(request: ConfirmRequest): Boolean {
        val answer = CompletableDeferred<Boolean>()
        pendingAnswer = answer
        _state.update { it.copy(pending = request, thinking = false) }
        if (settings.speakReplies) speaker.say("${request.title} ${request.body}")
        val result = try {
            answer.await()
        } finally {
            pendingAnswer = null
            _state.update { it.copy(pending = null, thinking = true) }
        }
        return result
    }

    // ---- helpers ----

    private fun currentBrain(): Brain =
        brain ?: Brain(settings.apiKey, actions, settings.model).also { brain = it }

    private fun reply(text: String) {
        addLine(ChatLine(false, text))
        if (settings.speakReplies) speaker.say(text)
    }

    private fun addLine(line: ChatLine) = _state.update { it.copy(lines = (it.lines + line).takeLast(20)) }

    override fun onCleared() {
        speaker.shutdown()
    }

    companion object {
        private val YES = Regex("""\b(yes|yeah|yep|send|ok|okay|sure|go ahead|do it|call|confirm)\b""")
        private val DONE = Regex("""^(done|clear|never ?mind|that's all|thanks|thank you|cancel)[.!]?$""")
        private val EMERGENCY = Regex("""\b(999|112|911|emergency|ambulance|call the police|fire brigade)\b""")
    }
}
