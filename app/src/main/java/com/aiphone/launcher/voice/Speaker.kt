package com.aiphone.launcher.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Reads replies aloud with the phone's text-to-speech voice. */
class Speaker(context: Context) : TextToSpeech.OnInitListener {
    private var ready = false
    private val tts = TextToSpeech(context.applicationContext, this)

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) tts.language = Locale.UK
    }

    fun say(text: String) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "reply")
    }

    fun stop() {
        tts.stop()
    }

    fun shutdown() = tts.shutdown()
}
