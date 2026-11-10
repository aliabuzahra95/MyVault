package com.myvault.app.data.dictation

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class WavAudioRecorder(
    private val context: Context,
) {
    companion object {
        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        const val BYTES_PER_SAMPLE = 2
        const val CHANNELS = 1
        const val WAV_HEADER_SIZE = 44
        const val MAX_FILE_SIZE_BYTES = 24 * 1024 * 1024 // 24 MB safety limit for Whisper

        // Energy thresholds for Voice Activity Detection (VAD).
        // Pure silence and low background ambient noise produce RMS typically under 120.
        // Audible human speech produces RMS consistently above 200.
        const val SPEECH_RMS_THRESHOLD = 200f
        const val MIN_VOICE_FRAMES_REQUIRED = 3 // ~190ms of audible voice energy
    }

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var currentOutputFile: File? = null
    private var isRecordingInternal = false

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    @Volatile
    private var peakRms = 0f

    @Volatile
    private var totalVoiceFrames = 0

    @Volatile
    private var totalFramesRecorded = 0

    val isRecording: Boolean
        get() = isRecordingInternal

    /**
     * Determines whether the recorded audio contains genuine intelligible speech energy
     * as opposed to pure silence, room hiss, or accidental brief taps.
     */
    fun hasSpeechActivity(): Boolean {
        return peakRms >= SPEECH_RMS_THRESHOLD && totalVoiceFrames >= MIN_VOICE_FRAMES_REQUIRED
    }

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope): File {
        if (isRecordingInternal) {
            currentOutputFile?.let { return it }
        }

        peakRms = 0f
        totalVoiceFrames = 0
        totalFramesRecorded = 0

        val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        val bufferSize = (minBufferSize * 2).coerceAtLeast(4096)

        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            bufferSize,
        )

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            error("Failed to initialize AudioRecord. Microphone may be unavailable or in use by another app.")
        }

        val cacheDir = File(context.cacheDir, "dictation").apply { mkdirs() }
        val outputFile = File(cacheDir, "dictation_${System.currentTimeMillis()}.wav")
        currentOutputFile = outputFile
        audioRecord = record

        // Reserve 44 bytes for WAV header
        FileOutputStream(outputFile).use { fos ->
            fos.write(ByteArray(WAV_HEADER_SIZE))
        }

        record.startRecording()
        isRecordingInternal = true

        recordingJob = scope.launch(Dispatchers.IO) {
            val shortBuffer = ShortArray(1024)
            val byteBuffer = ByteArray(2048)
            var totalBytesWritten = 0L

            FileOutputStream(outputFile, true).use { output ->
                while (isActive && isRecordingInternal) {
                    val readCount = record.read(shortBuffer, 0, shortBuffer.size)
                    if (readCount > 0) {
                        // Calculate RMS amplitude for live UI feedback & VAD
                        var sumSquares = 0.0
                        for (i in 0 until readCount) {
                            val sample = shortBuffer[i].toDouble()
                            sumSquares += sample * sample

                            // Convert short to little-endian bytes
                            val s = shortBuffer[i].toInt()
                            byteBuffer[i * 2] = (s and 0xFF).toByte()
                            byteBuffer[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                        }
                        val rms = sqrt(sumSquares / readCount).toFloat()

                        if (rms > peakRms) {
                            peakRms = rms
                        }
                        totalFramesRecorded++
                        if (rms >= SPEECH_RMS_THRESHOLD) {
                            totalVoiceFrames++
                        }

                        // Normalize 0..32767 to 0f..1f with slight boost for conversational sensitivity
                        val normalized = ((rms / 4000f).coerceIn(0f, 1f))
                        _amplitude.value = normalized

                        val bytesToWrite = readCount * 2
                        output.write(byteBuffer, 0, bytesToWrite)
                        totalBytesWritten += bytesToWrite

                        if (totalBytesWritten >= MAX_FILE_SIZE_BYTES) {
                            // Reached safety limit
                            break
                        }
                    } else if (readCount < 0) {
                        break
                    }
                }
                output.flush()
            }
        }

        return outputFile
    }

    fun stop(): File? {
        if (!isRecordingInternal) return currentOutputFile
        isRecordingInternal = false

        recordingJob?.cancel()
        recordingJob = null

        audioRecord?.apply {
            runCatching {
                if (recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    stop()
                }
            }
            release()
        }
        audioRecord = null
        _amplitude.value = 0f

        val file = currentOutputFile ?: return null
        if (!file.exists() || file.length() <= WAV_HEADER_SIZE) {
            file.delete()
            currentOutputFile = null
            return null
        }

        // Write the finalized WAV header with exact data length
        val dataLength = file.length() - WAV_HEADER_SIZE
        writeWavHeader(file, dataLength)

        currentOutputFile = null
        return file
    }

    fun cancel() {
        isRecordingInternal = false
        recordingJob?.cancel()
        recordingJob = null
        peakRms = 0f
        totalVoiceFrames = 0
        totalFramesRecorded = 0

        audioRecord?.apply {
            runCatching {
                if (recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    stop()
                }
            }
            release()
        }
        audioRecord = null
        _amplitude.value = 0f

        currentOutputFile?.let {
            if (it.exists()) it.delete()
        }
        currentOutputFile = null
    }

    private fun writeWavHeader(file: File, pcmDataLength: Long) {
        val totalDataLen = pcmDataLength + 36
        val byteRate = SAMPLE_RATE * CHANNELS * BYTES_PER_SAMPLE

        val header = ByteArray(WAV_HEADER_SIZE)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)

        // "RIFF"
        buffer.put('R'.code.toByte())
        buffer.put('I'.code.toByte())
        buffer.put('F'.code.toByte())
        buffer.put('F'.code.toByte())

        // Overall file size minus 8 bytes
        buffer.putInt(totalDataLen.toInt())

        // "WAVE"
        buffer.put('W'.code.toByte())
        buffer.put('A'.code.toByte())
        buffer.put('V'.code.toByte())
        buffer.put('E'.code.toByte())

        // "fmt "
        buffer.put('f'.code.toByte())
        buffer.put('m'.code.toByte())
        buffer.put('t'.code.toByte())
        buffer.put(' '.code.toByte())

        // Sub-chunk size: 16 for PCM
        buffer.putInt(16)

        // Audio format: 1 (PCM)
        buffer.putShort(1.toShort())

        // Number of channels
        buffer.putShort(CHANNELS.toShort())

        // Sample rate
        buffer.putInt(SAMPLE_RATE)

        // Byte rate
        buffer.putInt(byteRate)

        // Block align
        buffer.putShort((CHANNELS * BYTES_PER_SAMPLE).toShort())

        // Bits per sample
        buffer.putShort((BYTES_PER_SAMPLE * 8).toShort())

        // "data"
        buffer.put('d'.code.toByte())
        buffer.put('a'.code.toByte())
        buffer.put('t'.code.toByte())
        buffer.put('a'.code.toByte())

        // Data chunk length
        buffer.putInt(pcmDataLength.toInt())

        // Write header to beginning of file
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }
}
