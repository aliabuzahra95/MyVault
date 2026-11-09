package com.myvault.app.data.dictation

import com.myvault.app.ui.screens.VaultRichTextDocument

enum class DictationStatus {
    Idle,
    Starting,
    Listening,
    Processing,
    Transcribing,
    Structuring,
    Completed,
    Error,
}

enum class DictationMode(
    val storedValue: String,
    val displayName: String,
) {
    Standard(
        storedValue = "standard",
        displayName = "Standard",
    ),
    Live(
        storedValue = "live",
        displayName = "Live",
    );

    companion object {
        fun fromStoredValue(value: String): DictationMode =
            entries.firstOrNull { it.storedValue.equals(value, ignoreCase = true) } ?: Standard
    }
}

enum class DictationEngineType(
    val storedValue: String,
    val displayName: String,
    val shortName: String,
) {
    OpenAiWhisper(
        storedValue = "whisper",
        displayName = "Whisper AI (High Accuracy)",
        shortName = "Whisper AI",
    ),
    Offline(
        storedValue = "offline",
        displayName = "On-Device (Offline)",
        shortName = "Offline",
    );

    companion object {
        fun fromStoredValue(value: String): DictationEngineType =
            entries.firstOrNull { it.storedValue.equals(value, ignoreCase = true) } ?: OpenAiWhisper
    }
}

data class DictationUiState(
    val status: DictationStatus = DictationStatus.Idle,
    val mode: DictationMode = DictationMode.Standard,
    val engine: DictationEngineType = DictationEngineType.OpenAiWhisper,
    val elapsedSeconds: Int = 0,
    val audioAmplitude: Float = 0f,
    val provisionalText: String = "",
    val finalText: String = "",
    val liveFinalizedText: String = "",
    val liveProvisionalText: String = "",
    val errorMessage: String? = null,
    val targetNoteId: String? = null,
    val cursorPosition: Int = 0,
    val selectionLength: Int = 0,
    val lastRawTranscript: String? = null,
    val hasRestorableOriginal: Boolean = false,
) {
    val isRecording: Boolean
        get() = status == DictationStatus.Listening

    val isProcessing: Boolean
        get() = status == DictationStatus.Processing ||
            status == DictationStatus.Transcribing ||
            status == DictationStatus.Structuring

    val isStructuring: Boolean
        get() = status == DictationStatus.Structuring

    val isLiveMode: Boolean
        get() = mode == DictationMode.Live

    val isActive: Boolean
        get() = status != DictationStatus.Idle && status != DictationStatus.Completed
}

data class DictationResult(
    val text: String = "",
    val rawTranscript: String = "",
    val structuredDocument: VaultRichTextDocument? = null,
    val wasStructured: Boolean = false,
    val mode: DictationMode = DictationMode.Standard,
    val engineName: String = "",
    val latencyMs: Long = 0L,
    val errorMessage: String? = null,
) {
    val isSuccess: Boolean
        get() = errorMessage == null
}

object DictationPromptBuilder {
    const val DEFAULT_ISLAMIC_GLOSSARY =
        "Islamic philosophy, theology, kalam, aqidah, and fiqh: " +
        "Ibn Taymiyyah, kalam, aqidah, tawhid, wajib al-wujud, dalil al-imkan, jawhar, arad, " +
        "huduth, sifat, contingency, necessary existence, cosmological argument, " +
        "hadith, sunnah, usul al-fiqh, qiyas, ijma, mutakallimun, falsafa, tafsir, " +
        "dalil al-huduth, huduth al-ajsam, huduth al-arad, kulla shayin hadith, kulla shayin laha sabab, la buddah min sani' aw sabab."

    fun buildPrompt(customTerms: String? = null): String {
        val base = DEFAULT_ISLAMIC_GLOSSARY.trim()
        val custom = customTerms?.trim().orEmpty()
        return if (custom.isNotBlank()) {
            "$base, $custom"
        } else {
            base
        }
    }
}
