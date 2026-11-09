package com.myvault.app.data.dictation

enum class DictationStatus {
    Idle,
    Starting,
    Listening,
    Processing,
    Completed,
    Error,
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
    val engine: DictationEngineType = DictationEngineType.OpenAiWhisper,
    val elapsedSeconds: Int = 0,
    val audioAmplitude: Float = 0f,
    val provisionalText: String = "",
    val finalText: String = "",
    val errorMessage: String? = null,
    val targetNoteId: String? = null,
    val cursorPosition: Int = 0,
    val selectionLength: Int = 0,
) {
    val isRecording: Boolean
        get() = status == DictationStatus.Listening

    val isProcessing: Boolean
        get() = status == DictationStatus.Processing

    val isActive: Boolean
        get() = status != DictationStatus.Idle && status != DictationStatus.Completed
}

data class DictationResult(
    val text: String = "",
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
        "hadith, sunnah, usul al-fiqh, qiyas, ijma, mutakallimun, falsafa, tafsir."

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
