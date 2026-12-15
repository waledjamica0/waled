package com.example.util

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.util.Locale
import java.util.UUID

class VoiceSpeakerController(context: Context) {
    private var tts: TextToSpeech? = null
    private var isReady by mutableStateOf(false)
    var activeUtteranceId by mutableStateOf<String?>(null)
        private set

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val arLocale = Locale.forLanguageTag("ar")
                val res = tts?.setLanguage(arLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.getDefault())
                }
                isReady = true
            }
        }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    activeUtteranceId = utteranceId
                }

                override fun onDone(utteranceId: String?) {
                    if (activeUtteranceId == utteranceId) {
                        activeUtteranceId = null
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (activeUtteranceId == utteranceId) {
                        activeUtteranceId = null
                    }
                }
            })
        }
    }

    fun toggleSpeak(id: String, text: String) {
        if (activeUtteranceId == id) {
            stop()
            return
        }
        if (!isReady) return
        val cleanText = text.replace("**", "").replace("#", "").trim()
        if (cleanText.isEmpty()) return
        val utteranceId = id.ifBlank { UUID.randomUUID().toString() }
        activeUtteranceId = utteranceId
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        tts?.stop()
        activeUtteranceId = null
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        activeUtteranceId = null
    }
}

@Composable
fun rememberVoiceSpeaker(context: Context): VoiceSpeakerController {
    val controller = remember(context.applicationContext) { VoiceSpeakerController(context) }
    DisposableEffect(controller) {
        onDispose { controller.shutdown() }
    }
    return controller
}
