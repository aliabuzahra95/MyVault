package com.myvault.app.data.dictation

import com.myvault.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.UUID
import kotlin.system.measureTimeMillis

class WhisperTranscriptionClient(
    private val apiKeyProvider: () -> String = { BuildConfig.OPENAI_API_KEY.trim() },
    private val model: String = "whisper-1",
) {
    companion object {
        private const val TRANSCRIPTIONS_ENDPOINT = "https://api.openai.com/v1/audio/transcriptions"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 90_000
    }

    suspend fun transcribe(
        audioFile: File,
        prompt: String? = DictationPromptBuilder.DEFAULT_ISLAMIC_GLOSSARY,
    ): DictationResult = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        var measuredLatency = 0L

        try {
            val key = apiKeyProvider().trim()
            if (key.isBlank()) {
                return@withContext DictationResult(
                    engineName = "Whisper AI",
                    latencyMs = 0L,
                    errorMessage = "OpenAI API key is missing. Add MYVAULT_OPENAI_API_KEY to local.properties or enter it in settings.",
                )
            }

            if (!audioFile.exists() || !audioFile.isFile) {
                throw FileNotFoundException("Recording audio file was not found: ${audioFile.absolutePath}")
            }

            if (audioFile.length() <= WavAudioRecorder.WAV_HEADER_SIZE) {
                return@withContext DictationResult(
                    engineName = "Whisper AI",
                    latencyMs = 0L,
                    errorMessage = "No speech was detected in the recording.",
                )
            }

            lateinit var responseJson: JSONObject
            measuredLatency = measureTimeMillis {
                responseJson = postTranscription(key, audioFile, prompt)
            }

            val text = responseJson.optString("text").trim()

            if (isKnownSilenceHallucination(text)) {
                return@withContext DictationResult(
                    engineName = "Whisper AI",
                    latencyMs = measuredLatency,
                    errorMessage = "No speech was detected in the recording.",
                )
            }

            DictationResult(
                text = text,
                engineName = "Whisper AI",
                latencyMs = measuredLatency,
                errorMessage = null,
            )
        } catch (error: Throwable) {
            val latency = if (measuredLatency > 0L) measuredLatency else (System.currentTimeMillis() - startedAt)
            DictationResult(
                engineName = "Whisper AI",
                latencyMs = latency,
                errorMessage = error.toFriendlyMessage(),
            )
        } finally {
            // Guarantee cleanup of the temporary recording file
            runCatching {
                if (audioFile.exists()) {
                    audioFile.delete()
                }
            }
        }
    }

    private fun isKnownSilenceHallucination(text: String): Boolean {
        if (text.isBlank()) return true
        val normalized = text.trim().lowercase().removeSuffix(".")
        return normalized == "bi hurmati l-fatiha" ||
            normalized == "bi hurmatil fatiha" ||
            normalized == "al-fatiha" ||
            normalized == "al fatiha" ||
            normalized == "subtitles by" ||
            normalized == "thank you for watching" ||
            normalized == "thanks for watching" ||
            normalized.contains("amara.org")
    }

    private fun postTranscription(
        apiKey: String,
        audioFile: File,
        prompt: String?,
    ): JSONObject {
        val boundary = "MyVaultWhisperBoundary${UUID.randomUUID().toString().replace("-", "")}"
        val connection = (URL(TRANSCRIPTIONS_ENDPOINT).openConnection() as HttpURLConnection)

        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $apiKey")
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.setRequestProperty("Accept", "application/json")

            BufferedOutputStream(connection.outputStream).use { output ->
                output.writeFormField(boundary, "model", model)
                // Force English transcription language to guarantee no false classification into Indonesian/Malay
                output.writeFormField(boundary, "language", "en")
                // Temperature 0.0 forces deterministic greedy decoding and minimizes speculative hallucinations
                output.writeFormField(boundary, "temperature", "0.0")
                if (!prompt.isNullOrBlank()) {
                    output.writeFormField(boundary, "prompt", prompt.trim())
                }
                output.writeFormField(boundary, "response_format", "json")
                output.writeFileField(
                    boundary = boundary,
                    name = "file",
                    file = audioFile,
                    contentType = "audio/wav",
                )
                output.write("--$boundary--\r\n".toByteArray(Charsets.UTF_8))
                output.flush()
            }

            val responseCode = connection.responseCode
            val responseText = if (responseCode in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                val errorBody = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw WhisperApiException(responseCode, errorBody)
            }

            return JSONObject(responseText)
        } finally {
            connection.disconnect()
        }
    }

    private fun BufferedOutputStream.writeFormField(boundary: String, name: String, value: String) {
        write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
        write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray(Charsets.UTF_8))
        write(value.toByteArray(Charsets.UTF_8))
        write("\r\n".toByteArray(Charsets.UTF_8))
    }

    private fun BufferedOutputStream.writeFileField(
        boundary: String,
        name: String,
        file: File,
        contentType: String,
    ) {
        write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
        write("Content-Disposition: form-data; name=\"$name\"; filename=\"${file.name}\"\r\n".toByteArray(Charsets.UTF_8))
        write("Content-Type: $contentType\r\n\r\n".toByteArray(Charsets.UTF_8))
        file.inputStream().use { input ->
            input.copyTo(this)
        }
        write("\r\n".toByteArray(Charsets.UTF_8))
    }

    private fun Throwable.toFriendlyMessage(): String = when (this) {
        is UnknownHostException -> "No internet connection. Switch to Offline Recognizer in settings."
        is SocketTimeoutException -> "OpenAI request timed out. Check your connection or try again."
        is WhisperApiException -> when (statusCode) {
            401 -> "Invalid OpenAI API key. Update it in local.properties or settings."
            429 -> "OpenAI rate limit or credit quota exceeded. Check your OpenAI account."
            in 500..599 -> "OpenAI transcription service is temporarily unavailable. Try again shortly."
            else -> "OpenAI Whisper error ($statusCode): ${message ?: "Unknown error"}"
        }
        is IOException -> "Network error during transcription: ${message ?: "Connection failed"}"
        else -> message ?: "Transcription failed."
    }
}

class WhisperApiException(val statusCode: Int, responseBody: String) :
    IOException("HTTP $statusCode: $responseBody")
