package com.craig.claudewatch

import android.content.Context
import android.speech.tts.TextToSpeech

/** Reads Claude's replies aloud through the watch speaker / connected earbuds. */
class Speaker(context: Context) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    private var ready = false

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
    }

    fun speak(text: String) {
        if (!ready) return
        val max = TextToSpeech.getMaxSpeechInputLength() - 1
        val clipped = if (text.length > max) text.take(max) else text
        tts.speak(clipped.replace("•", ""), TextToSpeech.QUEUE_FLUSH, null, "claude-reply")
    }

    fun isSpeaking(): Boolean = ready && tts.isSpeaking

    fun stop() {
        if (ready) tts.stop()
    }

    fun shutdown() = tts.shutdown()
}
