package com.atomind.chat.data.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Thin wrapper over the platform TextToSpeech engine: queues sentences while a reply streams in. */
class TtsSpeaker(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private var engine: TextToSpeech? = TextToSpeech(appContext, this)
    private var ready = false
    private val queued = ArrayDeque<Pair<String, Boolean>>()

    /** Called on the TTS thread whenever speech starts or stops. */
    var onSpeakingChanged: ((Boolean) -> Unit)? = null

    var speaking: Boolean = false
        private set

    override fun onInit(status: Int) {
        val tts = engine ?: return
        if (status != TextToSpeech.SUCCESS) return
        val language = tts.setLanguage(Locale.SIMPLIFIED_CHINESE)
        if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.getDefault())
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = mark(true)
            override fun onDone(utteranceId: String?) = mark(false)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = mark(false)
        })
        ready = true
        while (queued.isNotEmpty()) {
            val (text, flush) = queued.removeFirst()
            enqueue(text, flush)
        }
    }

    fun speak(text: String, flush: Boolean = false) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!ready) {
            queued.addLast(clean to flush)
            return
        }
        enqueue(clean, flush)
    }

    fun stop() {
        engine?.stop()
        mark(false)
    }

    fun shutdown() {
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
        engine = null
        ready = false
        mark(false)
    }

    private fun enqueue(text: String, flush: Boolean) {
        val tts = engine ?: return
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts.speak(text, mode, null, "atomind-${System.nanoTime()}")
        mark(true)
    }

    private fun mark(value: Boolean) {
        if (speaking == value) return
        speaking = value
        onSpeakingChanged?.invoke(value)
    }
}
