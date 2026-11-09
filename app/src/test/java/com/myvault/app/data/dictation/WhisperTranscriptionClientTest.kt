package com.myvault.app.data.dictation

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream

class WhisperTranscriptionClientTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun missingApiKeyReturnsImmediateFriendlyError() = runBlocking {
        val client = WhisperTranscriptionClient(apiKeyProvider = { "" })
        val dummyFile = tempFolder.newFile("dummy.wav")

        val result = client.transcribe(dummyFile)

        assertFalse(result.isSuccess)
        assertTrue(result.errorMessage?.contains("OpenAI API key is missing") == true)
        assertEquals("Whisper AI", result.engineName)
    }

    @Test
    fun emptyAudioFileReturnsNoSpeechDetected() = runBlocking {
        val client = WhisperTranscriptionClient(apiKeyProvider = { "sk-testkey" })
        val emptyWav = tempFolder.newFile("empty.wav")
        // Write header only
        FileOutputStream(emptyWav).use { it.write(ByteArray(WavAudioRecorder.WAV_HEADER_SIZE)) }

        val result = client.transcribe(emptyWav)

        assertFalse(result.isSuccess)
        assertTrue(result.errorMessage?.contains("No speech was detected") == true)
    }

    @Test
    fun nonExistentFileCleansUpGracefully() = runBlocking {
        val client = WhisperTranscriptionClient(apiKeyProvider = { "sk-testkey" })
        val missingFile = File(tempFolder.root, "does_not_exist.wav")

        val result = client.transcribe(missingFile)

        assertFalse(result.isSuccess)
        assertTrue(result.errorMessage != null)
    }
}
