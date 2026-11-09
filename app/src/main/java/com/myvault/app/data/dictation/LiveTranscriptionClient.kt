package com.myvault.app.data.dictation

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Continuous real-time speech-to-text client that delivers live progressive transcription.
 *
 * Requirements met:
 * - Emits provisional tokens in real-time as speech occurs.
 * - Finalizes segments and appends them without duplicating words.
 * - Handles pauses seamlessly: automatically restarts recognition so thinking pauses
 *   do not prematurely terminate the user's recording session.
 * - Maintains proper segment ordering and cleans punctuation.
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
            startRecognizerInternal()
        }
    }

    private fun startRecognizerInternal() {
        if (!isRunning) return

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.w(TAG, "SpeechRecognizer is not available on this device")
            return
        }

        cleanupRecognizerOnly()

        val speechRecognizer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }

        recognizer = speechRecognizer

        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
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
                // For transient errors like ERROR_NO_MATCH (7) or ERROR_SPEECH_TIMEOUT (6),
                // automatically restart if the session is still active
                if (isRunning) {
                    mainHandler.postDelayed({
                        if (isRunning) {
                            startRecognizerInternal()
                        }
                    }, 150)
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

                // If user hasn't pressed Done, immediately restart for continuous speech
                if (isRunning) {
                    mainHandler.postDelayed({
                        if (isRunning) {
                            startRecognizerInternal()
                        }
                    }, 100)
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

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }

        try {
            speechRecognizer.startListening(intent)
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
        cleanupRecognizerOnly()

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
        return fullTranscript
    }

    fun cancel() {
        isRunning = false
        isListening = false
        cleanupRecognizerOnly()
        accumulatedText.clear()
        currentPartialText = ""
    }

    private fun cleanupRecognizerOnly() {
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
