package com.myvault.app.data.dictation

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class OfflineSpeechRecognizerClient(
    private val context: Context,
) {
    private var recognizer: SpeechRecognizer? = null
    private var pendingResult: CompletableDeferred<DictationResult>? = null
    private var isListeningInternal = false
    private var startedAt = 0L

    val isListening: Boolean
        get() = isListeningInternal

    fun isOnDeviceSupported(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } else {
            false
        }

    suspend fun startListening(
        onPartial: (String) -> Unit = {},
        onAmplitude: (Float) -> Unit = {},
    ): CompletableDeferred<DictationResult> = withContext(Dispatchers.Main) {
        cancel()

        val resultDeferred = CompletableDeferred<DictationResult>()
        pendingResult = resultDeferred
        startedAt = System.currentTimeMillis()

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            resultDeferred.complete(
                DictationResult(
                    engineName = "Offline Recognizer",
                    errorMessage = "Android speech recognition service is not available on this device.",
                )
            )
            return@withContext resultDeferred
        }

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
                isListeningInternal = true
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                // RMS dB typically ranges from -2 to 10
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                onAmplitude(normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                isListeningInternal = false
            }

            override fun onError(error: Int) {
                isListeningInternal = false
                val latency = System.currentTimeMillis() - startedAt
                val message = mapErrorCodeToMessage(error)
                pendingResult?.complete(
                    DictationResult(
                        engineName = "Offline Recognizer",
                        latencyMs = latency,
                        errorMessage = message,
                    )
                )
                cleanup()
            }

            override fun onResults(results: Bundle?) {
                isListeningInternal = false
                val latency = System.currentTimeMillis() - startedAt
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val transcript = matches?.firstOrNull()?.trim().orEmpty()

                pendingResult?.complete(
                    DictationResult(
                        text = transcript,
                        engineName = "Offline Recognizer",
                        latencyMs = latency,
                        errorMessage = if (transcript.isBlank()) "No speech detected." else null,
                    )
                )
                cleanup()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                if (text.isNotBlank()) {
                    onPartial(text)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }

        try {
            speechRecognizer.startListening(intent)
        } catch (error: Throwable) {
            isListeningInternal = false
            resultDeferred.complete(
                DictationResult(
                    engineName = "Offline Recognizer",
                    errorMessage = "Failed to start speech recognition: ${error.message}",
                )
            )
            cleanup()
        }

        resultDeferred
    }

    suspend fun stopListening(): Unit = withContext(Dispatchers.Main) {
        if (!isListeningInternal) return@withContext
        isListeningInternal = false
        try {
            recognizer?.stopListening()
        } catch (_: Throwable) {}
    }

    suspend fun cancel(): Unit = withContext(Dispatchers.Main) {
        isListeningInternal = false
        pendingResult?.cancel()
        pendingResult = null
        cleanup()
    }

    private fun cleanup() {
        try {
            recognizer?.destroy()
        } catch (_: Throwable) {}
        recognizer = null
    }

    private fun mapErrorCodeToMessage(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Please check your microphone."
        SpeechRecognizer.ERROR_CLIENT -> "Speech recognition client error."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK -> "Network error during speech recognition."
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network connection timed out."
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech was recognised. Please try speaking again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Please try again."
        SpeechRecognizer.ERROR_SERVER -> "Recognition server error."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
        else -> "Speech recognition encountered an error (code $error)."
    }
}
