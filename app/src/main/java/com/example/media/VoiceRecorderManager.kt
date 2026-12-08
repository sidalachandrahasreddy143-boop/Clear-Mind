package com.example.media

import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import com.example.config.BridgeConfig
import com.example.model.AudioAttachment
import java.io.File

sealed class VoiceStartResult {
    data object Started : VoiceStartResult()
    data class Unavailable(val reason: String) : VoiceStartResult()
    data class Failed(val message: String) : VoiceStartResult()
}

sealed class VoiceStopResult {
    data class Recorded(val attachment: AudioAttachment) : VoiceStopResult()
    data class Failed(val message: String) : VoiceStopResult()
}

class VoiceRecorderManager(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    fun hasMicrophoneHardware(): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

    fun startRecording(): VoiceStartResult {
        if (!hasMicrophoneHardware()) {
            return VoiceStartResult.Unavailable(
                "This device does not appear to have an available microphone."
            )
        }

        releaseRecorderOnly()
        deletePendingFile()

        val dir = File(context.cacheDir, "voice_notes").apply { mkdirs() }
        val file = File(dir, "voice_note_${System.currentTimeMillis()}.m4a")
        outputFile = file

        return try {
            val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            instance.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(64_000)
                setMaxFileSize(BridgeConfig.MAX_AUDIO_BYTES)
                setMaxDuration(BridgeConfig.MAX_AUDIO_DURATION_MS.toInt())
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = instance
            startedAtMs = System.currentTimeMillis()
            VoiceStartResult.Started
        } catch (e: SecurityException) {
            cleanupOnFailure()
            VoiceStartResult.Failed(
                "Microphone access was blocked by the system. Please enable microphone permission in App Settings."
            )
        } catch (e: Exception) {
            cleanupOnFailure()
            VoiceStartResult.Failed(
                "Could not start recording. Another app may be using the microphone, or this audio format is unsupported here."
            )
        }
    }

    fun stopRecording(): VoiceStopResult {
        val currentRecorder = recorder
        val file = outputFile
        if (currentRecorder == null || file == null) {
            cleanupOnFailure()
            return VoiceStopResult.Failed("No active recording was found.")
        }

        val durationMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
        return try {
            currentRecorder.stop()
            releaseRecorderOnly()

            val sizeBytes = file.length()
            val validationError = AttachmentValidator.validateAudioMetadata("audio/mp4", sizeBytes)
            if (validationError != null) {
                file.delete()
                outputFile = null
                VoiceStopResult.Failed(validationError)
            } else {
                outputFile = null
                VoiceStopResult.Recorded(
                    AudioAttachment(
                        filePath = file.absolutePath,
                        fileName = file.name,
                        mimeType = "audio/mp4",
                        sizeBytes = sizeBytes,
                        durationMs = durationMs
                    )
                )
            }
        } catch (_: RuntimeException) {
            cleanupOnFailure()
            VoiceStopResult.Failed(
                "The voice note was too short or could not be saved. Try holding the recording for at least 1 second."
            )
        }
    }

    fun cancelAndRelease() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
            // Ignore stop failures when cancelling
        }
        cleanupOnFailure()
    }

    fun deleteFileIfExists(filePath: String?) {
        if (!filePath.isNullOrBlank()) {
            try {
                File(filePath).delete()
            } catch (_: Exception) {
                // Ignore cleanup failure
            }
        }
    }

    private fun releaseRecorderOnly() {
        try {
            recorder?.reset()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
    }

    private fun deletePendingFile() {
        outputFile?.let { file ->
            if (file.exists()) {
                file.delete()
            }
        }
        outputFile = null
    }

    private fun cleanupOnFailure() {
        releaseRecorderOnly()
        deletePendingFile()
    }
}
