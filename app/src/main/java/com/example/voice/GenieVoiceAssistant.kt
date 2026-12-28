package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID

private const val TAG = "GenieVoiceAssistant"

/**
 * On-device Voice Assistant helper for Twiggy Genie (English & Hinglish):
 * - Speech-to-Text via Android SpeechRecognizer (+ RecognizerIntent fallback)
 * - Text-to-Speech via Android TextToSpeech (en-IN preferred with safe fallback)
 * All callbacks are marshaled onto the main thread safely.
 */
class GenieVoiceAssistant(
    context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onVoiceError: (String) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null
    private var isReleased = false

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (isReleased) return@TextToSpeech
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val indiaLocale = Locale.forLanguageTag("en-IN")
                    val res = engine.setLanguage(indiaLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.ENGLISH)
                    }
                    engine.setSpeechRate(1.0f)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            postMain { onSpeakingChanged(true) }
                        }

                        override fun onDone(utteranceId: String?) {
                            postMain { onSpeakingChanged(false) }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            postMain { onSpeakingChanged(false) }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            postMain { onSpeakingChanged(false) }
                        }
                    })
                    ttsReady = true
                    pendingSpeech?.let { queued ->
                        pendingSpeech = null
                        speak(queued)
                    }
                } else {
                    Log.w(TAG, "TextToSpeech init returned status=$status")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "TextToSpeech initialization failed", e)
        }
    }

    fun isSpeechRecognizerAvailable(): Boolean = try {
        SpeechRecognizer.isRecognitionAvailable(appContext)
    } catch (e: Exception) {
        Log.w(TAG, "Error checking SpeechRecognizer availability", e)
        false
    }

    fun buildRecognizerIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your order or support question…")
    }

    fun startListening(): Boolean {
        if (isReleased) return false
        stopSpeaking()

        if (!isSpeechRecognizerAvailable()) {
            onListeningChanged(false)
            return false
        }

        return try {
            destroyRecognizerOnly()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    postMain { onListeningChanged(true) }
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) = Unit

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    postMain { onListeningChanged(false) }
                }

                override fun onError(error: Int) {
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error. Please try again."
                        SpeechRecognizer.ERROR_CLIENT -> "Voice recognition stopped."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice ordering."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition."
                        SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that. Tap the mic and try again."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice service is busy. Please wait a second."
                        SpeechRecognizer.ERROR_SERVER -> "Speech service temporarily unavailable."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the mic to speak."
                        else -> "Voice input couldn't start. Try typing or tapping the mic again."
                    }
                    postMain {
                        onListeningChanged(false)
                        if (error != SpeechRecognizer.ERROR_CLIENT) {
                            onVoiceError(message)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()?.trim().orEmpty()
                    postMain {
                        onListeningChanged(false)
                        if (text.isNotBlank()) onFinalText(text)
                        else onVoiceError("I didn't hear any words. Please try again.")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        postMain { onPartialText(partial) }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            speechRecognizer = recognizer
            recognizer.startListening(buildRecognizerIntent())
            onListeningChanged(true)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            onListeningChanged(false)
            onVoiceError("Voice input unavailable on this device.")
            false
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        postMain { onListeningChanged(false) }
    }

    fun speak(rawText: String) {
        if (isReleased) return
        val clean = sanitizeForSpeech(rawText)
        if (clean.isBlank()) return
        if (!ttsReady) {
            pendingSpeech = clean
            return
        }
        try {
            val engine = tts ?: return
            val utteranceId = "genie_${UUID.randomUUID().toString().take(8)}"
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (e: Exception) {
            Log.w(TAG, "Failed speaking reply", e)
            postMain { onSpeakingChanged(false) }
        }
    }

    fun stopSpeaking() {
        try {
            pendingSpeech = null
            tts?.stop()
        } catch (_: Exception) {
        }
        postMain { onSpeakingChanged(false) }
    }

    private fun destroyRecognizerOnly() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            speechRecognizer = null
        }
    }

    fun release() {
        isReleased = true
        destroyRecognizerOnly()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        } finally {
            tts = null
            ttsReady = false
            pendingSpeech = null
        }
    }

    private fun postMain(block: () -> Unit) {
        if (isReleased) return
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else mainHandler.post(block)
    }

    private fun sanitizeForSpeech(text: String): String =
        text
            .replace(Regex("`+"), "")
            .replace(Regex("\\*+"), "")
            .replace(Regex("#+\\s*"), "")
            .replace(Regex("•"), ", ")
            .replace("₹", "rupees ")
            .replace("Rs ", "rupees ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(900)
}
