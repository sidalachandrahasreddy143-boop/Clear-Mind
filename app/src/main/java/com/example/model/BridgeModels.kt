package com.example.model

import android.graphics.Bitmap
import com.example.config.BridgeLanguage
import com.example.config.ChatModelTier
import com.example.config.ClarityMode
import com.example.config.LiveVoiceMode
import com.example.config.StudioAspectRatio

enum class UrgencyLevel(val wireValue: String, val label: String) {
    LOW("low", "Low urgency"),
    MEDIUM("medium", "Moderate urgency"),
    HIGH("high", "High urgency"),
    NOT_APPLICABLE("not_applicable", "Not applicable");

    companion object {
        fun fromWire(value: String?): UrgencyLevel {
            val normalized = value?.trim()?.lowercase()
            return entries.firstOrNull { it.wireValue == normalized } ?: NOT_APPLICABLE
        }
    }
}

data class GroundingSource(
    val title: String,
    val url: String,
    val sourceType: String = "web" // "web" or "maps"
)

data class BridgeResult(
    val title: String,
    val summary: String,
    val urgency: UrgencyLevel,
    val steps: List<String>,
    val facts: List<String>,
    val questions: List<String>,
    val isSampleDemo: Boolean = false,
    val modelUsed: String? = null,
    val mode: ClarityMode = ClarityMode.CLARITY,
    val verdict: String? = null,
    val score: Int? = null,
    val criteriaBreakdown: List<String> = emptyList(),
    val groundingSources: List<GroundingSource> = emptyList()
)

data class ImageAttachment(
    val uriString: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val bitmap: Bitmap
)

data class AudioAttachment(
    val filePath: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long
)

data class DocumentAttachment(
    val uriString: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val pdfBytes: ByteArray? = null,
    val extractedText: String? = null
)

data class BridgeAnalysisRequest(
    val text: String,
    val language: BridgeLanguage,
    val mode: ClarityMode = ClarityMode.CLARITY,
    val useSearchGrounding: Boolean = false,
    val image: ImageAttachment? = null,
    val audio: AudioAttachment? = null,
    val document: DocumentAttachment? = null
)

data class BridgeServiceInfo(
    val providerName: String,
    val isConfigured: Boolean,
    val primaryModel: String,
    val fallbackModel: String,
    val attestationMechanism: String,
    val usingCustomApiKey: Boolean = false,
    val maskedCustomApiKey: String? = null
)

sealed interface AnalysisUiState {
    data object Empty : AnalysisUiState
    data object Loading : AnalysisUiState
    data class Success(val result: BridgeResult) : AnalysisUiState
    data class Error(
        val title: String,
        val message: String,
        val actionHint: String
    ) : AnalysisUiState
}

sealed interface RecordingUiState {
    data object Idle : RecordingUiState
    data class Recording(val elapsedMs: Long) : RecordingUiState
    data class PermissionDenied(val permanentlyDenied: Boolean) : RecordingUiState
    data class Unavailable(val reason: String) : RecordingUiState
    data class Error(val message: String) : RecordingUiState
}

sealed interface CameraUiState {
    data object Idle : CameraUiState
    data class PermissionDenied(val permanentlyDenied: Boolean) : CameraUiState
    data class Unavailable(val reason: String) : CameraUiState
}

data class ChatUiMessage(
    val id: String,
    val role: String, // "user" or "model"
    val content: String,
    val modelTier: ChatModelTier = ChatModelTier.BALANCED,
    val searchGrounded: Boolean = false,
    val mapsGrounded: Boolean = false,
    val groundingSources: List<GroundingSource> = emptyList(),
    val isStreaming: Boolean = false
)

sealed interface StudioUiState {
    data object Empty : StudioUiState
    data object Generating : StudioUiState
    data class Success(
        val bitmap: Bitmap,
        val prompt: String,
        val aspectRatio: StudioAspectRatio,
        val wasEdit: Boolean
    ) : StudioUiState
    data class Error(val title: String, val message: String) : StudioUiState
}

data class LiveTranscriptLine(
    val id: String,
    val speaker: String, // "You" or "Bridge"
    val text: String
)

sealed interface LiveConnectionState {
    data object Idle : LiveConnectionState
    data object Connecting : LiveConnectionState
    data class Active(
        val mode: LiveVoiceMode,
        val targetLanguage: BridgeLanguage
    ) : LiveConnectionState
    data class PermissionDenied(val permanentlyDenied: Boolean) : LiveConnectionState
    data class Error(val message: String) : LiveConnectionState
}
