package com.example.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ApiKeyStore
import com.example.ai.ApiKeyValidator
import com.example.ai.BridgeAiException
import com.example.ai.BridgeAiRepository
import com.example.ai.ChatStreamEvent
import com.example.ai.CustomApiKeyConfig
import com.example.ai.FirebaseBridgeAiRepository
import com.example.ai.InMemoryApiKeyStore
import com.example.ai.LiveVoiceHandle
import com.example.config.BridgeConfig
import com.example.config.BridgeLanguage
import com.example.config.ChatModelTier
import com.example.config.ClarityMode
import com.example.config.LiveVoiceMode
import com.example.config.StudioAspectRatio
import com.example.data.BridgeHistoryRepository
import com.example.data.InMemoryBridgeHistoryRepository
import com.example.data.SavedAnalysisRecord
import com.example.data.SavedChatMessage
import com.example.media.AttachmentValidator
import com.example.model.AnalysisUiState
import com.example.model.AudioAttachment
import com.example.model.BridgeAnalysisRequest
import com.example.model.BridgeResult
import com.example.model.BridgeServiceInfo
import com.example.model.CameraUiState
import com.example.model.ChatUiMessage
import com.example.model.DocumentAttachment
import com.example.model.GroundingSource
import com.example.model.ImageAttachment
import com.example.model.LiveConnectionState
import com.example.model.LiveTranscriptLine
import com.example.model.RecordingUiState
import com.example.model.StudioUiState
import com.example.model.UrgencyLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class BridgeTab(val label: String) {
    CLARITY("Clarity"),
    CHAT("Chat"),
    STUDIO("Studio"),
    LIVE("Live")
}

data class BridgeUiState(
    val activeTab: BridgeTab = BridgeTab.CLARITY,
    val selectedMode: ClarityMode = ClarityMode.CLARITY,
    val inputText: String = "",
    val selectedLanguage: BridgeLanguage = BridgeLanguage.ENGLISH,
    val useSearchGrounding: Boolean = false,
    val imageAttachment: ImageAttachment? = null,
    val audioAttachment: AudioAttachment? = null,
    val documentAttachment: DocumentAttachment? = null,
    val analysisState: AnalysisUiState = AnalysisUiState.Empty,
    val recordingState: RecordingUiState = RecordingUiState.Idle,
    val cameraState: CameraUiState = CameraUiState.Idle,
    val validationError: String? = null,
    val isSettingsOpen: Boolean = false,
    // Saved history from Firestore
    val savedHistory: List<SavedAnalysisRecord> = emptyList(),
    val historyError: String? = null,
    // Multi-turn Gemini Chat
    val chatMessages: List<ChatUiMessage> = emptyList(),
    val chatDraft: String = "",
    val chatTier: ChatModelTier = ChatModelTier.BALANCED,
    val chatUseGoogleSearch: Boolean = false,
    val chatUseGoogleMaps: Boolean = false,
    val isChatSending: Boolean = false,
    val chatError: String? = null,
    // Image Studio
    val studioPrompt: String = "",
    val studioSourceImage: ImageAttachment? = null,
    val studioAspectRatio: StudioAspectRatio = StudioAspectRatio.SQUARE,
    val studioState: StudioUiState = StudioUiState.Empty,
    // Live Voice
    val liveMode: LiveVoiceMode = LiveVoiceMode.CONVERSATION,
    val liveLanguage: BridgeLanguage = BridgeLanguage.ENGLISH,
    val liveConnectionState: LiveConnectionState = LiveConnectionState.Idle,
    val liveTranscripts: List<LiveTranscriptLine> = emptyList(),
    // User-supplied personal Gemini API key slot
    val customApiKeyConfig: CustomApiKeyConfig = CustomApiKeyConfig(),
    val apiKeyFeedbackError: String? = null,
    val apiKeyFeedbackSuccess: String? = null
)

class BridgeViewModel(
    private val userId: String = "local-preview",
    private val aiRepository: BridgeAiRepository = FirebaseBridgeAiRepository(),
    private val historyRepository: BridgeHistoryRepository = InMemoryBridgeHistoryRepository(),
    private val apiKeyStore: ApiKeyStore = InMemoryApiKeyStore(),
    initialLanguage: BridgeLanguage = BridgeLanguage.ENGLISH
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        BridgeUiState(
            selectedLanguage = initialLanguage,
            liveLanguage = initialLanguage,
            customApiKeyConfig = apiKeyStore.load(userId)
        )
    )
    val uiState: StateFlow<BridgeUiState> = _uiState.asStateFlow()

    val serviceInfo: BridgeServiceInfo
        get() = aiRepository.serviceInfo()

    private var liveVoiceHandle: LiveVoiceHandle? = null
    private var chatJob: Job? = null
    private var studioJob: Job? = null

    init {
        observeFirestoreData()
    }

    private fun observeFirestoreData() {
        viewModelScope.launch {
            historyRepository.observeAnalyses(userId)
                .catch { error ->
                    _uiState.update {
                        it.copy(
                            historyError = error.localizedMessage
                                ?: "Could not load saved history right now."
                        )
                    }
                }
                .collect { records ->
                    _uiState.update {
                        it.copy(
                            savedHistory = records,
                            historyError = null
                        )
                    }
                }
        }

        viewModelScope.launch {
            historyRepository.observeChatMessages(userId)
                .catch { error ->
                    _uiState.update {
                        it.copy(
                            chatError = error.localizedMessage
                                ?: "Could not sync chat messages right now."
                        )
                    }
                }
                .collect { savedMessages ->
                    val mapped = savedMessages.map { saved ->
                        ChatUiMessage(
                            id = saved.id,
                            role = saved.role,
                            content = saved.content,
                            modelTier = ChatModelTier.entries.firstOrNull {
                                it.wireValue == saved.modelTier
                            } ?: ChatModelTier.BALANCED,
                            searchGrounded = saved.searchGrounded,
                            mapsGrounded = saved.mapsGrounded,
                            groundingSources = saved.groundingSources.mapNotNull(::decodeSourceLine)
                        )
                    }
                    _uiState.update { state ->
                        val streamingTail = state.chatMessages.filter { it.isStreaming }
                        val combined = if (streamingTail.isNotEmpty() && state.isChatSending) {
                            mapped + streamingTail
                        } else {
                            mapped
                        }
                        state.copy(chatMessages = combined)
                    }
                }
        }
    }

    fun selectTab(tab: BridgeTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun onModeSelected(mode: ClarityMode) {
        _uiState.update { it.copy(selectedMode = mode, validationError = null) }
    }

    fun onTextChanged(rawText: String) {
        val clipped = if (rawText.length > BridgeConfig.MAX_TEXT_LENGTH) {
            rawText.take(BridgeConfig.MAX_TEXT_LENGTH)
        } else {
            rawText
        }
        val lengthNotice = if (rawText.length > BridgeConfig.MAX_TEXT_LENGTH) {
            "Maximum length of ${BridgeConfig.MAX_TEXT_LENGTH} characters reached."
        } else {
            null
        }
        _uiState.update { state ->
            state.copy(
                inputText = clipped,
                validationError = lengthNotice
            )
        }
    }

    fun onLanguageSelected(language: BridgeLanguage) {
        _uiState.update { it.copy(selectedLanguage = language) }
    }

    fun onToggleSearchGrounding(enabled: Boolean) {
        _uiState.update { it.copy(useSearchGrounding = enabled) }
    }

    fun onImageAttached(attachment: ImageAttachment) {
        _uiState.update {
            it.copy(
                imageAttachment = attachment,
                cameraState = CameraUiState.Idle,
                validationError = null
            )
        }
    }

    fun onImageValidationError(message: String) {
        _uiState.update { it.copy(validationError = message) }
    }

    fun removeImage() {
        _uiState.update { it.copy(imageAttachment = null) }
    }

    fun onCameraPermissionDenied(permanentlyDenied: Boolean) {
        _uiState.update {
            it.copy(cameraState = CameraUiState.PermissionDenied(permanentlyDenied))
        }
    }

    fun onCameraUnavailable(reason: String) {
        _uiState.update {
            it.copy(cameraState = CameraUiState.Unavailable(reason))
        }
    }

    fun clearCameraState() {
        _uiState.update { it.copy(cameraState = CameraUiState.Idle) }
    }

    fun onDocumentAttached(document: DocumentAttachment) {
        _uiState.update {
            it.copy(
                documentAttachment = document,
                selectedMode = if (it.selectedMode == ClarityMode.CLARITY) {
                    ClarityMode.DOCUMENT
                } else {
                    it.selectedMode
                },
                validationError = null
            )
        }
    }

    fun onDocumentValidationError(message: String) {
        _uiState.update { it.copy(validationError = message) }
    }

    fun removeDocument() {
        _uiState.update { it.copy(documentAttachment = null) }
    }

    fun onAudioRecordingStarted() {
        _uiState.update {
            it.copy(
                recordingState = RecordingUiState.Recording(elapsedMs = 0L),
                validationError = null
            )
        }
    }

    fun onAudioRecordingTick(elapsedMs: Long) {
        _uiState.update { state ->
            if (state.recordingState is RecordingUiState.Recording) {
                state.copy(recordingState = RecordingUiState.Recording(elapsedMs))
            } else {
                state
            }
        }
    }

    fun onAudioRecorded(attachment: AudioAttachment) {
        _uiState.update {
            it.copy(
                audioAttachment = attachment,
                recordingState = RecordingUiState.Idle,
                validationError = null
            )
        }
    }

    fun onAudioPermissionDenied(permanentlyDenied: Boolean) {
        _uiState.update {
            it.copy(recordingState = RecordingUiState.PermissionDenied(permanentlyDenied))
        }
    }

    fun onAudioUnavailable(reason: String) {
        _uiState.update {
            it.copy(recordingState = RecordingUiState.Unavailable(reason))
        }
    }

    fun onAudioError(message: String) {
        _uiState.update {
            it.copy(recordingState = RecordingUiState.Error(message))
        }
    }

    fun onAudioCancelled() {
        _uiState.update { it.copy(recordingState = RecordingUiState.Idle) }
    }

    fun removeAudio() {
        _uiState.update {
            it.copy(
                audioAttachment = null,
                recordingState = RecordingUiState.Idle
            )
        }
    }

    fun submitForClarity() {
        val current = _uiState.value
        if (current.analysisState is AnalysisUiState.Loading) {
            return
        }
        if (current.recordingState is RecordingUiState.Recording) {
            _uiState.update {
                it.copy(validationError = "Please stop your voice recording before submitting.")
            }
            return
        }

        val validationMessage = AttachmentValidator.validateTextInput(
            text = current.inputText,
            hasImage = current.imageAttachment != null,
            hasAudio = current.audioAttachment != null,
            hasDocument = current.documentAttachment != null
        )
        if (validationMessage != null) {
            _uiState.update { it.copy(validationError = validationMessage) }
            return
        }

        _uiState.update {
            it.copy(
                validationError = null,
                analysisState = AnalysisUiState.Loading
            )
        }

        val request = BridgeAnalysisRequest(
            text = current.inputText,
            language = current.selectedLanguage,
            mode = current.selectedMode,
            useSearchGrounding = current.useSearchGrounding,
            image = current.imageAttachment,
            audio = current.audioAttachment,
            document = current.documentAttachment
        )

        viewModelScope.launch {
            try {
                val result = aiRepository.analyze(request)
                _uiState.update {
                    it.copy(analysisState = AnalysisUiState.Success(result))
                }
                persistResultToHistory(request, result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeAiException) {
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisUiState.Error(
                            title = e.userTitle,
                            message = e.userMessage,
                            actionHint = e.actionHint
                        )
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisUiState.Error(
                            title = "Could not complete request",
                            message = "An unexpected error occurred while analyzing your input.",
                            actionHint = "Your inputs are preserved. Please try again."
                        )
                    )
                }
            }
        }
    }

    private suspend fun persistResultToHistory(
        request: BridgeAnalysisRequest,
        result: BridgeResult
    ) {
        if (result.isSampleDemo) return
        val preview = request.text.trim().ifBlank {
            request.document?.fileName
                ?: request.image?.fileName
                ?: request.audio?.fileName
                ?: result.title
        }
        val record = SavedAnalysisRecord(
            userId = userId,
            mode = request.mode.wireValue,
            title = result.title,
            promptPreview = preview,
            summary = result.summary,
            urgency = result.urgency.wireValue,
            language = request.language.name,
            verdict = result.verdict,
            score = result.score?.toLong(),
            steps = result.steps,
            facts = result.facts,
            questions = result.questions,
            groundingSources = result.groundingSources.map(::encodeSourceLine)
        )
        historyRepository.saveAnalysis(userId, record)
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        historyError = err.localizedMessage
                            ?: "Result shown, but cloud history save failed."
                    )
                }
            }
    }

    fun selectHistoryRecord(record: SavedAnalysisRecord) {
        val mode = ClarityMode.entries.firstOrNull { it.wireValue == record.mode } ?: ClarityMode.CLARITY
        val restored = BridgeResult(
            title = record.title,
            summary = record.summary,
            urgency = UrgencyLevel.fromWire(record.urgency),
            steps = record.steps,
            facts = record.facts,
            questions = record.questions,
            isSampleDemo = false,
            modelUsed = null,
            mode = mode,
            verdict = record.verdict,
            score = record.score?.toInt(),
            groundingSources = record.groundingSources.mapNotNull(::decodeSourceLine)
        )
        _uiState.update {
            it.copy(
                activeTab = BridgeTab.CLARITY,
                analysisState = AnalysisUiState.Success(restored)
            )
        }
    }

    fun deleteHistoryRecord(analysisId: String) {
        viewModelScope.launch {
            historyRepository.deleteAnalysis(userId, analysisId)
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            historyError = err.localizedMessage
                                ?: "Could not delete saved item."
                        )
                    }
                }
        }
    }

    fun loadSampleDemo() {
        _uiState.update {
            it.copy(
                activeTab = BridgeTab.CLARITY,
                validationError = null,
                analysisState = AnalysisUiState.Success(BridgeConfig.SAMPLE_CLARITY_RESULT),
                isSettingsOpen = false
            )
        }
    }

    fun clearResult() {
        _uiState.update { it.copy(analysisState = AnalysisUiState.Empty) }
    }

    fun openSettings() {
        _uiState.update { it.copy(isSettingsOpen = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(isSettingsOpen = false) }
    }

    // ---- Gemini Chat ----

    fun onChatDraftChanged(text: String) {
        _uiState.update { it.copy(chatDraft = text.take(BridgeConfig.MAX_TEXT_LENGTH), chatError = null) }
    }

    fun onChatTierSelected(tier: ChatModelTier) {
        _uiState.update { it.copy(chatTier = tier) }
    }

    fun onToggleChatSearch() {
        _uiState.update { it.copy(chatUseGoogleSearch = !it.chatUseGoogleSearch) }
    }

    fun onToggleChatMaps() {
        _uiState.update { it.copy(chatUseGoogleMaps = !it.chatUseGoogleMaps) }
    }

    fun sendChatMessage() {
        val current = _uiState.value
        val messageText = current.chatDraft.trim()
        if (messageText.isEmpty() || current.isChatSending) return

        val historySnapshot = current.chatMessages.filter { !it.isStreaming }
        val tempUserMsg = ChatUiMessage(
            id = "pending_user_${UUID.randomUUID()}",
            role = "user",
            content = messageText,
            modelTier = current.chatTier,
            searchGrounded = current.chatUseGoogleSearch,
            mapsGrounded = current.chatUseGoogleMaps
        )
        val streamingId = "streaming_${UUID.randomUUID()}"
        val pendingModelMsg = ChatUiMessage(
            id = streamingId,
            role = "model",
            content = "",
            modelTier = current.chatTier,
            searchGrounded = current.chatUseGoogleSearch,
            mapsGrounded = current.chatUseGoogleMaps,
            isStreaming = true
        )

        _uiState.update {
            it.copy(
                chatDraft = "",
                isChatSending = true,
                chatError = null,
                chatMessages = historySnapshot + tempUserMsg + pendingModelMsg
            )
        }

        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            historyRepository.addChatMessage(
                userId,
                SavedChatMessage(
                    userId = userId,
                    role = "user",
                    content = messageText,
                    modelTier = current.chatTier.wireValue,
                    searchGrounded = current.chatUseGoogleSearch,
                    mapsGrounded = current.chatUseGoogleMaps
                )
            )

            try {
                aiRepository.sendChatMessageStream(
                    history = historySnapshot,
                    userMessage = messageText,
                    tier = current.chatTier,
                    language = current.selectedLanguage,
                    useGoogleSearch = current.chatUseGoogleSearch,
                    useGoogleMaps = current.chatUseGoogleMaps
                ).collect { event ->
                    when (event) {
                        is ChatStreamEvent.Delta -> {
                            _uiState.update { state ->
                                val updated = state.chatMessages.map { msg ->
                                    if (msg.id == streamingId) {
                                        msg.copy(content = msg.content + event.textChunk)
                                    } else {
                                        msg
                                    }
                                }
                                state.copy(chatMessages = updated)
                            }
                        }
                        is ChatStreamEvent.Completed -> {
                            _uiState.update { state ->
                                val updated = state.chatMessages.map { msg ->
                                    if (msg.id == streamingId) {
                                        msg.copy(
                                            content = event.fullText,
                                            groundingSources = event.groundingSources,
                                            isStreaming = false
                                        )
                                    } else {
                                        msg
                                    }
                                }
                                state.copy(chatMessages = updated, isChatSending = false)
                            }
                            historyRepository.addChatMessage(
                                userId,
                                SavedChatMessage(
                                    userId = userId,
                                    role = "model",
                                    content = event.fullText,
                                    modelTier = current.chatTier.wireValue,
                                    searchGrounded = current.chatUseGoogleSearch,
                                    mapsGrounded = current.chatUseGoogleMaps,
                                    groundingSources = event.groundingSources.map(::encodeSourceLine)
                                )
                            )
                        }
                    }
                }
                _uiState.update { it.copy(isChatSending = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeAiException) {
                _uiState.update { state ->
                    state.copy(
                        isChatSending = false,
                        chatMessages = state.chatMessages.filterNot { it.id == streamingId },
                        chatError = "${e.userTitle}: ${e.userMessage}"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        isChatSending = false,
                        chatMessages = state.chatMessages.filterNot { it.id == streamingId },
                        chatError = e.localizedMessage ?: "Failed to get response from Gemini."
                    )
                }
            }
        }
    }

    fun clearChatHistory() {
        if (_uiState.value.isChatSending) return
        viewModelScope.launch {
            historyRepository.clearChatHistory(userId)
                .onSuccess {
                    _uiState.update { it.copy(chatMessages = emptyList(), chatError = null) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(chatError = err.localizedMessage ?: "Could not clear chat history.")
                    }
                }
        }
    }

    // ---- Image Studio ----

    fun onStudioPromptChanged(text: String) {
        _uiState.update { it.copy(studioPrompt = text.take(1000)) }
    }

    fun onStudioSourceImageAttached(attachment: ImageAttachment) {
        _uiState.update {
            it.copy(
                studioSourceImage = attachment,
                cameraState = CameraUiState.Idle
            )
        }
    }

    fun onStudioImageValidationError(message: String) {
        _uiState.update {
            it.copy(studioState = StudioUiState.Error("Invalid image", message))
        }
    }

    fun removeStudioSourceImage() {
        _uiState.update { it.copy(studioSourceImage = null) }
    }

    fun onStudioAspectRatioSelected(ratio: StudioAspectRatio) {
        _uiState.update { it.copy(studioAspectRatio = ratio) }
    }

    fun generateOrEditStudioImage() {
        val current = _uiState.value
        if (current.studioState is StudioUiState.Generating) return
        val prompt = current.studioPrompt.trim()
        if (prompt.isEmpty()) {
            _uiState.update {
                it.copy(
                    studioState = StudioUiState.Error(
                        title = "Prompt required",
                        message = "Describe the image you want to create or how to edit your photo."
                    )
                )
            }
            return
        }

        _uiState.update { it.copy(studioState = StudioUiState.Generating) }
        studioJob?.cancel()
        studioJob = viewModelScope.launch {
            try {
                val bitmap: Bitmap = aiRepository.generateOrEditImage(
                    prompt = prompt,
                    sourceImage = current.studioSourceImage?.bitmap,
                    aspectRatio = current.studioAspectRatio
                )
                _uiState.update {
                    it.copy(
                        studioState = StudioUiState.Success(
                            bitmap = bitmap,
                            prompt = prompt,
                            aspectRatio = current.studioAspectRatio,
                            wasEdit = current.studioSourceImage != null
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeAiException) {
                _uiState.update {
                    it.copy(studioState = StudioUiState.Error(e.userTitle, e.userMessage))
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        studioState = StudioUiState.Error(
                            title = "Image generation failed",
                            message = e.localizedMessage ?: "Could not generate image."
                        )
                    )
                }
            }
        }
    }

    fun useGeneratedImageForEdit() {
        val success = _uiState.value.studioState as? StudioUiState.Success ?: return
        val attachment = ImageAttachment(
            uriString = "studio://generated",
            fileName = "studio_edit.png",
            mimeType = "image/png",
            sizeBytes = success.bitmap.byteCount.toLong(),
            bitmap = success.bitmap
        )
        _uiState.update { it.copy(studioSourceImage = attachment) }
    }

    fun sendGeneratedImageToClarity() {
        val success = _uiState.value.studioState as? StudioUiState.Success ?: return
        val attachment = ImageAttachment(
            uriString = "studio://generated",
            fileName = "studio_artwork.png",
            mimeType = "image/png",
            sizeBytes = success.bitmap.byteCount.toLong(),
            bitmap = success.bitmap
        )
        _uiState.update {
            it.copy(
                activeTab = BridgeTab.CLARITY,
                selectedMode = ClarityMode.CLARITY,
                imageAttachment = attachment
            )
        }
    }

    // ---- Live Voice & Translation ----

    fun onLiveModeSelected(mode: LiveVoiceMode) {
        _uiState.update { it.copy(liveMode = mode) }
    }

    fun onLiveLanguageSelected(language: BridgeLanguage) {
        _uiState.update { it.copy(liveLanguage = language) }
    }

    fun onLivePermissionDenied(permanentlyDenied: Boolean) {
        _uiState.update {
            it.copy(liveConnectionState = LiveConnectionState.PermissionDenied(permanentlyDenied))
        }
    }

    fun startLiveSession() {
        val current = _uiState.value
        if (current.liveConnectionState is LiveConnectionState.Connecting ||
            current.liveConnectionState is LiveConnectionState.Active
        ) {
            return
        }

        _uiState.update {
            it.copy(liveConnectionState = LiveConnectionState.Connecting)
        }

        viewModelScope.launch {
            try {
                val handle = aiRepository.startLiveVoiceSession(
                    mode = current.liveMode,
                    targetLanguage = current.liveLanguage,
                    onTranscript = { speaker, text ->
                        _uiState.update { state ->
                            val updated = (state.liveTranscripts + LiveTranscriptLine(
                                id = UUID.randomUUID().toString(),
                                speaker = speaker,
                                text = text
                            )).takeLast(40)
                            state.copy(liveTranscripts = updated)
                        }
                    }
                )
                liveVoiceHandle = handle
                _uiState.update {
                    it.copy(
                        liveConnectionState = LiveConnectionState.Active(
                            mode = current.liveMode,
                            targetLanguage = current.liveLanguage
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BridgeAiException) {
                _uiState.update {
                    it.copy(
                        liveConnectionState = LiveConnectionState.Error("${e.userTitle}: ${e.userMessage}")
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        liveConnectionState = LiveConnectionState.Error(
                            e.localizedMessage ?: "Could not start live voice session."
                        )
                    )
                }
            }
        }
    }

    fun stopLiveSession() {
        val handle = liveVoiceHandle
        liveVoiceHandle = null
        _uiState.update { it.copy(liveConnectionState = LiveConnectionState.Idle) }
        if (handle != null) {
            viewModelScope.launch {
                runCatching { handle.stop() }
            }
        }
    }

    fun clearLiveTranscripts() {
        _uiState.update { it.copy(liveTranscripts = emptyList()) }
    }

    // ---- Personal Gemini API Key Slot ----

    fun saveCustomApiKey(rawKey: String, enableImmediately: Boolean = true) {
        val error = ApiKeyValidator.validate(rawKey)
        if (error != null) {
            _uiState.update {
                it.copy(
                    apiKeyFeedbackError = error,
                    apiKeyFeedbackSuccess = null
                )
            }
            return
        }
        val cleanKey = rawKey.trim()
        val updated = CustomApiKeyConfig(
            apiKey = cleanKey,
            isEnabled = enableImmediately
        )
        apiKeyStore.save(userId, updated)
        _uiState.update {
            it.copy(
                customApiKeyConfig = updated,
                apiKeyFeedbackError = null,
                apiKeyFeedbackSuccess = if (enableImmediately) {
                    "Personal Gemini API key saved and active."
                } else {
                    "Personal Gemini API key saved (currently paused)."
                }
            )
        }
    }

    fun setCustomApiKeyEnabled(enabled: Boolean) {
        val currentKey = _uiState.value.customApiKeyConfig.apiKey
        if (enabled && currentKey.isBlank()) {
            _uiState.update {
                it.copy(
                    apiKeyFeedbackError = "Save a Gemini API key first before enabling personal key mode.",
                    apiKeyFeedbackSuccess = null
                )
            }
            return
        }
        val updated = CustomApiKeyConfig(
            apiKey = currentKey,
            isEnabled = enabled
        )
        apiKeyStore.save(userId, updated)
        _uiState.update {
            it.copy(
                customApiKeyConfig = updated,
                apiKeyFeedbackError = null,
                apiKeyFeedbackSuccess = if (enabled) {
                    "Switched to your personal Gemini API key."
                } else {
                    "Switched back to built-in Firebase AI Logic."
                }
            )
        }
    }

    fun clearCustomApiKey() {
        apiKeyStore.clear(userId)
        _uiState.update {
            it.copy(
                customApiKeyConfig = CustomApiKeyConfig(),
                apiKeyFeedbackError = null,
                apiKeyFeedbackSuccess = "Personal API key removed. Using built-in Firebase AI Logic."
            )
        }
    }

    override fun onCleared() {
        val handle = liveVoiceHandle
        liveVoiceHandle = null
        if (handle != null) {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                runCatching { handle.stop() }
            }
        }
        super.onCleared()
    }

    private fun encodeSourceLine(source: GroundingSource): String =
        "${source.title.replace("|", " ")}|${source.url}|${source.sourceType}"

    private fun decodeSourceLine(raw: String): GroundingSource? {
        val parts = raw.split("|")
        return when {
            parts.size >= 3 -> GroundingSource(
                title = parts[0].ifBlank { parts[1] },
                url = parts[1],
                sourceType = parts[2]
            )
            parts.size == 2 -> GroundingSource(title = parts[0], url = parts[1])
            raw.startsWith("http") -> GroundingSource(title = raw, url = raw)
            else -> null
        }
    }
}
