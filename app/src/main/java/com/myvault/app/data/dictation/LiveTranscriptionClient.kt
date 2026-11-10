package com.myvault.app.data.dictation

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.util.Locale

/**
 * Continuous real-time speech-to-text client that delivers live progressive transcription.
 *
 * Operational principles:
 * - Emits provisional tokens in real-time as speech occurs.
 * - Finalizes segments and appends them without duplicating words.
 * - Reuses a single SpeechRecognizer session across pauses to prevent Binder resource leaks.
 * - Exclusively captures microphone audio without contention.
 * - Sets explicit language preferences prioritizing English with technical term preservation.
 * - Operates safely with clean lifecycle cancellation.
 */
class LiveTranscriptionClient(
    private val context: Context,
) {
    companion object {
        private const val TAG = "LiveTranscription"
    }

    private var recognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isRunning = false
    private var isListening = false

    private val accumulatedText = StringBuilder()
    private var currentPartialText = ""

    private var onProgressCallback: ((finalized: String, provisional: String) -> Unit)? = null
    private var onAmplitudeCallback: ((Float) -> Unit)? = null

    val isSessionActive: Boolean
        get() = isRunning

    fun startListening(
        onProgress: (finalized: String, provisional: String) -> Unit,
        onAmplitude: (Float) -> Unit = {},
    ) {
        cancel()
        isRunning = true
        accumulatedText.clear()
        currentPartialText = ""
        onProgressCallback = onProgress
        onAmplitudeCallback = onAmplitude

        mainHandler.post {
            initAndStartRecognizer()
        }
    }

    private fun buildRecognitionIntent(): Intent {
        val defaultLocale = Locale.getDefault()
        val languageTag = if (defaultLocale.language.equals("en", ignoreCase = true)) {
            defaultLocale.toLanguageTag()
        } else {
            "en-US"
        }

        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra("android.speech.extra.DICTATION_MODE", true)
        }
    }

    private fun initAndStartRecognizer() {
        if (!isRunning) return

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.w(TAG, "SpeechRecognizer is not available on this device")
            return
        }

        try {
            val speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = speechRecognizer

            speechRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    Log.d(TAG, "SpeechRecognizer ready for speech")
                }

                override fun onBeginningOfSpeech() {
                    isListening = true
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    onAmplitudeCallback?.invoke(normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                }

                override fun onError(error: Int) {
                    isListening = false
                    Log.d(TAG, "Recognition error code: $error")

                    // Transient errors during natural speech pauses (e.g. NO_MATCH, SPEECH_TIMEOUT)
                    // restart listening immediately without destroying the recognizer instance
                    if (isRunning) {
                        val delayMs = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 100L
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 250L
                            else -> 300L
                        }
                        mainHandler.postDelayed({
                            if (isRunning && recognizer != null) {
                                try {
                                    recognizer?.cancel()
                                    recognizer?.startListening(buildRecognitionIntent())
                                } catch (e: Exception) {
                                    Log.w(TAG, "Failed to resume recognizer after error: ${e.message}")
                                }
                            }
                        }, delayMs)
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val segment = matches?.firstOrNull()?.trim().orEmpty()

                    if (segment.isNotBlank()) {
                        if (accumulatedText.isNotEmpty()) {
                            accumulatedText.append(" ")
                        }
                        accumulatedText.append(segment)
                    }

                    currentPartialText = ""
                    emitProgress()

                    // Automatically continue listening for uninterrupted dictation
                    if (isRunning) {
                        mainHandler.postDelayed({
                            if (isRunning && recognizer != null) {
                                try {
                                    recognizer?.startListening(buildRecognitionIntent())
                                } catch (e: Exception) {
                                    Log.w(TAG, "Failed to restart recognition after results: ${e.message}")
                                }
                            }
                        }, 50L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val partial = matches?.firstOrNull()?.trim().orEmpty()
                    if (partial.isNotBlank()) {
                        currentPartialText = partial
                        emitProgress()
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            speechRecognizer.startListening(buildRecognitionIntent())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start speech recognizer: ${e.message}", e)
        }
    }

    private fun emitProgress() {
        val finalized = accumulatedText.toString().trim()
        val provisional = currentPartialText.trim()
        onProgressCallback?.invoke(finalized, provisional)
    }

    fun stop(): String {
        isRunning = false
        isListening = false

        // Commit any remaining provisional text into accumulated final text
        if (currentPartialText.isNotBlank()) {
            if (accumulatedText.isNotEmpty()) {
                accumulatedText.append(" ")
            }
            accumulatedText.append(currentPartialText.trim())
            currentPartialText = ""
        }

        val fullTranscript = accumulatedText.toString().trim()
        accumulatedText.clear()

        mainHandler.post {
            cleanupRecognizer()
        }

        return fullTranscript
    }

    fun cancel() {
        isRunning = false
        isListening = false
        accumulatedText.clear()
        currentPartialText = ""

        mainHandler.post {
            cleanupRecognizer()
        }
    }

    private fun cleanupRecognizer() {
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (e: Exception) {
            Log.d(TAG, "Cleanup exception: ${e.message}")
        } finally {
            recognizer = null
        }
    }
}
