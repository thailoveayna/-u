package com.example.ai

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.AppLanguage
import java.util.UUID

/**
 * Local low-latency speech synthesizer for Aura AI DJ radio commentary.
 * Coordinates music volume ducking callbacks cleanly when speech starts and finishes.
 */
class AiDjVoiceHost(
    appContext: Context,
    private val onSpeechStart: () -> Unit,
    private val onSpeechDone: () -> Unit
) {
    companion object {
        private const val TAG = "AiDjVoiceHost"
    }

    private val context = appContext.applicationContext
    private var tts: TextToSpeech? = null
    @Volatile private var isReady: Boolean = false
    @Volatile private var pendingText: String? = null
    @Volatile private var pendingLanguage: AppLanguage = AppLanguage.VIETNAMESE

    private fun ensureInitialized() {
        if (tts != null) return
        runCatching {
            tts = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isReady = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            onSpeechStart()
                        }

                        override fun onDone(utteranceId: String?) {
                            onSpeechDone()
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            onSpeechDone()
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            onSpeechDone()
                        }
                    })
                    val queued = pendingText
                    val queuedLang = pendingLanguage
                    pendingText = null
                    if (!queued.isNullOrBlank()) {
                        speakInternal(queued, queuedLang)
                    }
                } else {
                    Log.w(TAG, "TextToSpeech init returned status=$status")
                    pendingText = null
                    onSpeechDone()
                }
            }
        }.onFailure {
            Log.e(TAG, "Failed to initialize TextToSpeech", it)
            onSpeechDone()
        }
    }

    fun speak(text: String, language: AppLanguage) {
        val clean = text.trim()
        if (clean.isBlank()) {
            onSpeechDone()
            return
        }
        if (!isReady) {
            pendingText = clean
            pendingLanguage = language
            ensureInitialized()
            return
        }
        speakInternal(clean, language)
    }

    private fun speakInternal(text: String, language: AppLanguage) {
        val engine = tts ?: run {
            onSpeechDone()
            return
        }
        runCatching {
            val localeResult = engine.setLanguage(language.locale)
            if (localeResult == TextToSpeech.LANG_MISSING_DATA || localeResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(java.util.Locale.US)
            }
            engine.setSpeechRate(1.04f)
            engine.setPitch(0.98f)
            val utteranceId = "aura_dj_${UUID.randomUUID()}"
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                onSpeechDone()
            }
        }.onFailure {
            Log.e(TAG, "Failed to speak DJ commentary", it)
            onSpeechDone()
        }
    }

    fun stop() {
        pendingText = null
        runCatching { tts?.stop() }
        onSpeechDone()
    }

    fun release() {
        pendingText = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }
}
