package com.myvault.app.data.dictation

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import com.myvault.app.ui.screens.VaultRichTextDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class DictationCoordinator(
    private val context: Context,
    private val scope: CoroutineScope,
    private val recorder: WavAudioRecorder = WavAudioRecorder(context),
    private val whisperClient: WhisperTranscriptionClient = WhisperTranscriptionClient(),
    private val offlineClient: OfflineSpeechRecognizerClient = OfflineSpeechRecognizerClient(context),
    private val liveClient: LiveTranscriptionClient = LiveTranscriptionClient(context),
    private val structuringClient: DictationStructuringClient = DictationStructuringClient(),
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _uiState = MutableStateFlow(DictationUiState())
    val uiState: StateFlow<DictationUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var amplitudeJob: Job? = null
    private var currentRecordedFile: File? = null
    private var customGlossary: String? = null

    fun setEngine(engine: DictationEngineType) {
        if (_uiState.value.isRecording) {
            cancelDictation()
        }
        _uiState.update { it.copy(engine = engine, errorMessage = null) }
    }

    fun setMode(mode: DictationMode) {
        if (_uiState.value.isRecording) return
        _uiState.update { it.copy(mode = mode, errorMessage = null) }
    }

    fun setCustomGlossary(glossary: String?) {
        customGlossary = glossary
    }

    fun startDictation(
        noteId: String,
        cursorPosition: Int,
        selectionLength: Int = 0,
    ) {
        if (_uiState.value.isRecording || _uiState.value.isProcessing) {
            return
        }

        requestAudioFocus()

        _uiState.update {
            it.copy(
                status = DictationStatus.Starting,
                elapsedSeconds = 0,
                audioAmplitude = 0f,
                provisionalText = "",
                finalText = "",
                liveFinalizedText = "",
                liveProvisionalText = "",
                errorMessage = null,
                targetNoteId = noteId,
                cursorPosition = cursorPosition,
                selectionLength = selectionLength,
                hasRestorableOriginal = false,
            )
        }

        val mode = _uiState.value.mode
        val engine = _uiState.value.engine

        if (mode == DictationMode.Live) {
            try {
                currentRecordedFile = null
                _uiState.update { it.copy(status = DictationStatus.Listening) }
                startTimer()

                // In Live mode, LiveTranscriptionClient has exclusive mic access
                liveClient.startListening(
                    onProgress = { finalized, provisional ->
                        _uiState.update {
                            it.copy(
                                liveFinalizedText = finalized,
                                liveProvisionalText = provisional,
                                provisionalText = if (finalized.isBlank()) provisional else "$finalized $provisional".trim(),
                            )
                        }
                    },
                    onAmplitude = { amp ->
                        _uiState.update { it.copy(audioAmplitude = amp) }
                    },
                )
            } catch (error: Throwable) {
                abandonAudioFocus()
                _uiState.update {
                    it.copy(
                        status = DictationStatus.Error,
                        errorMessage = error.message ?: "Failed to start live transcription.",
                    )
                }
            }
        } else if (engine == DictationEngineType.OpenAiWhisper) {
            try {
                val file = recorder.start(scope)
                currentRecordedFile = file
                _uiState.update { it.copy(status = DictationStatus.Listening) }
                startTimer()
                startAmplitudeCollector()
            } catch (error: Throwable) {
                abandonAudioFocus()
                _uiState.update {
                    it.copy(
                        status = DictationStatus.Error,
                        errorMessage = error.message ?: "Failed to start microphone recording.",
                    )
                }
            }
        } else {
            scope.launch {
                try {
                    val deferred = offlineClient.startListening(
                        onPartial = { partial ->
                            _uiState.update { it.copy(provisionalText = partial) }
                        },
                        onAmplitude = { amp ->
                            _uiState.update { it.copy(audioAmplitude = amp) }
                        },
                    )
                    _uiState.update { it.copy(status = DictationStatus.Listening) }
                    startTimer()

                    val result = deferred.await()
                    handleOfflineResult(result)
                } catch (error: Throwable) {
                    abandonAudioFocus()
                    _uiState.update {
                        it.copy(
                            status = DictationStatus.Error,
                            errorMessage = error.message ?: "Failed to start offline recognizer.",
                        )
                    }
                }
            }
        }
    }

    fun stopDictation(
        precedingContext: String? = null,
        onResult: (
            text: String,
            structuredDoc: VaultRichTextDocument?,
            rawTranscript: String,
            targetNoteId: String,
            cursorPosition: Int,
            selectionLength: Int,
        ) -> Unit,
    ) {
        if (!_uiState.value.isRecording) return

        val state = _uiState.value
        val noteId = state.targetNoteId ?: return
        val cursor = state.cursorPosition
        val selLen = state.selectionLength
        val isLive = state.mode == DictationMode.Live

        _uiState.update { it.copy(status = DictationStatus.Transcribing) }
        stopTimer()
        stopAmplitudeCollector()

        if (isLive) {
            val liveTranscript = liveClient.stop().trim()
            currentRecordedFile = null

            if (liveTranscript.isBlank()) {
                abandonAudioFocus()
                showTransientStatus("No speech detected.")
                return
            }

            scope.launch {
                val rawText = liveTranscript
                _uiState.update {
                    it.copy(
                        status = DictationStatus.Structuring,
                        provisionalText = rawText,
                    )
                }

                val structuringResult = structuringClient.structureTranscript(rawText, precedingContext)
                abandonAudioFocus()

                val finalDoc = structuringResult.document
                val wasStructured = structuringResult.isSuccess && finalDoc.text.isNotBlank()

                if (finalDoc.text.isBlank()) {
                    // Input had no substantive thought (e.g. cancelled thought)
                    _uiState.update {
                        it.copy(
                            status = DictationStatus.Idle,
                            provisionalText = "",
                            finalText = "",
                            errorMessage = null,
                        )
                    }
                    return@launch
                }

                _uiState.update {
                    it.copy(
                        status = DictationStatus.Completed,
                        finalText = finalDoc.text,
                        lastRawTranscript = rawText,
                        hasRestorableOriginal = wasStructured,
                        errorMessage = null,
                    )
                }

                onResult(
                    finalDoc.text,
                    if (wasStructured) finalDoc else null,
                    rawText,
                    noteId,
                    cursor,
                    selLen,
                )

                if (!wasStructured) {
                    delay(350)
                    _uiState.update {
                        if (it.status == DictationStatus.Completed) {
                            it.copy(status = DictationStatus.Idle)
                        } else it
                    }
                }
            }
        } else if (state.engine == DictationEngineType.OpenAiWhisper) {
            val audioFile = recorder.stop()
            val hasSpeech = recorder.hasSpeechActivity()
            currentRecordedFile = null

            // Validate that the recording contains genuine audible speech energy before contacting Whisper
            if (audioFile == null || !audioFile.exists() || audioFile.length() <= WavAudioRecorder.WAV_HEADER_SIZE || !hasSpeech) {
                audioFile?.delete()
                abandonAudioFocus()
                showTransientStatus("No speech detected.")
                return
            }

            scope.launch {
                val prompt = DictationPromptBuilder.buildPrompt(customGlossary)
                val result = whisperClient.transcribe(audioFile, prompt)

                if (result.isSuccess && result.text.isNotBlank()) {
                    val rawText = result.text.trim()
                    _uiState.update {
                        it.copy(
                            status = DictationStatus.Structuring,
                            provisionalText = rawText,
                        )
                    }

                    val structuringResult = structuringClient.structureTranscript(rawText, precedingContext)
                    abandonAudioFocus()

                    val finalDoc = structuringResult.document
                    val wasStructured = structuringResult.isSuccess && finalDoc.text.isNotBlank()

                    if (finalDoc.text.isBlank()) {
                        _uiState.update {
                            it.copy(
                                status = DictationStatus.Idle,
                                provisionalText = "",
                                finalText = "",
                                errorMessage = null,
                            )
                        }
                        return@launch
                    }

                    _uiState.update {
                        it.copy(
                            status = DictationStatus.Completed,
                            finalText = finalDoc.text,
                            lastRawTranscript = rawText,
                            hasRestorableOriginal = wasStructured,
                            errorMessage = null,
                        )
                    }

                    onResult(
                        finalDoc.text,
                        if (wasStructured) finalDoc else null,
                        rawText,
                        noteId,
                        cursor,
                        selLen,
                    )

                    if (!wasStructured) {
                        delay(350)
                        _uiState.update {
                            if (it.status == DictationStatus.Completed) {
                                it.copy(status = DictationStatus.Idle)
                            } else it
                        }
                    }
                } else {
                    abandonAudioFocus()
                    showTransientStatus(result.errorMessage ?: "No speech detected.")
                }
            }
        } else {
            scope.launch {
                offlineClient.stopListening()
            }
        }
    }

    private fun showTransientStatus(message: String) {
        scope.launch {
            _uiState.update {
                it.copy(
                    status = DictationStatus.Error,
                    errorMessage = message,
                    provisionalText = "",
                    finalText = "",
                    liveFinalizedText = "",
                    liveProvisionalText = "",
                )
            }
            delay(2500)
            _uiState.update {
                if (it.errorMessage == message) {
                    it.copy(status = DictationStatus.Idle, errorMessage = null)
                } else it
            }
        }
    }

    private fun handleOfflineResult(result: DictationResult) {
        abandonAudioFocus()
        stopTimer()

        val state = _uiState.value
        val noteId = state.targetNoteId ?: return

        if (result.isSuccess && result.text.isNotBlank()) {
            _uiState.update {
                it.copy(
                    status = DictationStatus.Completed,
                    finalText = result.text,
                    errorMessage = null,
                )
            }
        } else {
            showTransientStatus(result.errorMessage ?: "Offline transcription failed.")
        }
    }

    fun dismissRestorableOriginal() {
        _uiState.update {
            it.copy(
                status = DictationStatus.Idle,
                hasRestorableOriginal = false,
                lastRawTranscript = null,
            )
        }
    }

    fun cancelDictation() {
        stopTimer()
        stopAmplitudeCollector()

        if (_uiState.value.mode == DictationMode.Live) {
            liveClient.cancel()
        } else if (_uiState.value.engine == DictationEngineType.OpenAiWhisper) {
            recorder.cancel()
            currentRecordedFile?.let { if (it.exists()) it.delete() }
            currentRecordedFile = null
        } else {
            scope.launch {
                offlineClient.cancel()
            }
        }

        abandonAudioFocus()
        _uiState.update {
            it.copy(
                status = DictationStatus.Idle,
                elapsedSeconds = 0,
                audioAmplitude = 0f,
                provisionalText = "",
                finalText = "",
                liveFinalizedText = "",
                liveProvisionalText = "",
                errorMessage = null,
            )
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(status = DictationStatus.Idle, errorMessage = null) }
    }

    private fun startTimer() {
        stopTimer()
        timerJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(1000)
                _uiState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun startAmplitudeCollector() {
        stopAmplitudeCollector()
        amplitudeJob = scope.launch(Dispatchers.Default) {
            recorder.amplitude.collect { amp ->
                _uiState.update { it.copy(audioAmplitude = amp) }
            }
        }
    }

    private fun stopAmplitudeCollector() {
        amplitudeJob?.cancel()
        amplitudeJob = null
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener { focusChange ->
                    if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                        focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                    ) {
                        cancelDictation()
                    }
                }
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                { focusChange ->
                    if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                        focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                    ) {
                        cancelDictation()
                    }
                },
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE,
            )
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(null)
        }
    }
}
