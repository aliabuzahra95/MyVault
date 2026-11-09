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
        is WhisperApiException -> when (statusCode) {
            401 -> "Invalid OpenAI API key. Please check your credentials in settings."
            429 -> "OpenAI rate limit or usage limit reached. Please verify your account billing."
            in 500..599 -> "OpenAI transcription server error ($statusCode). Please try again in a moment."
            else -> {
                val parsed = runCatching { JSONObject(errorBody).optJSONObject("error")?.optString("message") }.getOrNull()
                parsed?.takeIf { it.isNotBlank() } ?: "Transcription failed ($statusCode)."
            }
        }
        is SocketTimeoutException -> "Transcription request timed out. Please check your network connection."
        is UnknownHostException -> "No internet connection. Please reconnect or switch to Offline dictation."
        is IOException -> message ?: "Network error during transcription."
        else -> message ?: "Unexpected dictation error."
    }

    class WhisperApiException(val statusCode: Int, val errorBody: String) :
        Exception("Whisper transcription failed with HTTP $statusCode: $errorBody")
}
