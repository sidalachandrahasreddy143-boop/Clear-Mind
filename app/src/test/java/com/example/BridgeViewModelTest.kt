package com.example

import android.graphics.Bitmap
import com.example.ai.ApiKeyValidator
import com.example.ai.BridgeAiException
import com.example.ai.BridgeAiRepository
import com.example.ai.ChatStreamEvent
import com.example.ai.CustomApiKeyConfig
import com.example.ai.FirebaseBridgeAiRepository
import com.example.ai.InMemoryApiKeyStore
import com.example.ai.LiveVoiceHandle
import com.example.ai.SharedPrefsApiKeyStore
import com.example.config.BridgeLanguage
import com.example.config.ChatModelTier
import com.example.config.ClarityMode
import com.example.config.LiveVoiceMode
import com.example.config.StudioAspectRatio
import com.example.data.InMemoryBridgeHistoryRepository
import com.example.model.AnalysisUiState
import com.example.model.AudioAttachment
import com.example.model.BridgeAnalysisRequest
import com.example.model.BridgeResult
import com.example.model.BridgeServiceInfo
import com.example.model.CameraUiState
import com.example.model.ChatUiMessage
import com.example.model.GroundingSource
import com.example.model.ImageAttachment
import com.example.model.LiveConnectionState
import com.example.model.RecordingUiState
import com.example.model.StudioUiState
import com.example.model.UrgencyLevel
import com.example.ui.BridgeViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BridgeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeBridgeAiRepository(
        private val analyzeHandler: suspend (BridgeAnalysisRequest) -> BridgeResult = {
            BridgeResult(
                title = "Default",
                summary = "Default summary",
                urgency = UrgencyLevel.NOT_APPLICABLE,
                steps = emptyList(),
                facts = emptyList(),
                questions = emptyList()
            )
        },
        private val imageHandler: suspend (String, Bitmap?, StudioAspectRatio) -> Bitmap = { _, _, _ ->
            Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        }
    ) : BridgeAiRepository {
        var callCount = 0
        var lastRequest: BridgeAnalysisRequest? = null
        var liveStopCalled = false

        override suspend fun analyze(request: BridgeAnalysisRequest): BridgeResult {
            callCount++
            lastRequest = request
            return analyzeHandler(request)
        }

        override fun sendChatMessageStream(
            history: List<ChatUiMessage>,
            userMessage: String,
            tier: ChatModelTier,
            language: BridgeLanguage,
            useGoogleSearch: Boolean,
            useGoogleMaps: Boolean
        ): Flow<ChatStreamEvent> = flow {
            emit(ChatStreamEvent.Delta("Hello "))
            emit(
                ChatStreamEvent.Completed(
                    fullText = "Hello grounded answer for: $userMessage",
                    groundingSources = if (useGoogleSearch) {
                        listOf(GroundingSource("Example Search", "https://example.com"))
                    } else {
                        emptyList()
                    }
                )
            )
        }

        override suspend fun generateOrEditImage(
            prompt: String,
            sourceImage: Bitmap?,
            aspectRatio: StudioAspectRatio
        ): Bitmap = imageHandler(prompt, sourceImage, aspectRatio)

        override suspend fun startLiveVoiceSession(
            mode: LiveVoiceMode,
            targetLanguage: BridgeLanguage,
            onTranscript: (speaker: String, text: String) -> Unit
        ): LiveVoiceHandle {
            onTranscript("You", "Hello ClearMind")
            onTranscript("ClearMind", "Hi there, how can I help?")
            return object : LiveVoiceHandle {
                override suspend fun stop() {
                    liveStopCalled = true
                }
            }
        }

        override fun serviceInfo(): BridgeServiceInfo = BridgeServiceInfo(
            providerName = "Test AI Provider",
            isConfigured = true,
            primaryModel = "gemini-4-hydrogen",
            fallbackModel = "gemini-3.5-flash-lite",
            attestationMechanism = "App Check"
        )
    }

    @Test
    fun `empty submission shows validation error and does not call AI`() = runTest {
        val repo = FakeBridgeAiRepository(analyzeHandler = { error("Should not be called") })
        val viewModel = BridgeViewModel("user-1", repo, InMemoryBridgeHistoryRepository())

        viewModel.submitForClarity()
        advanceUntilIdle()

        assertEquals(0, repo.callCount)
        assertNotNull(viewModel.uiState.value.validationError)
        assertTrue(viewModel.uiState.value.analysisState is AnalysisUiState.Empty)
    }

    @Test
    fun `successful decision analysis saves to Firestore history and can be deleted`() = runTest {
        val historyRepo = InMemoryBridgeHistoryRepository()
        val repo = FakeBridgeAiRepository(analyzeHandler = { request ->
            assertEquals(BridgeLanguage.TELUGU, request.language)
            assertEquals(ClarityMode.DECISION, request.mode)
            BridgeResult(
                title = "Lease Comparison",
                summary = "Option B offers better long-term predictability.",
                urgency = UrgencyLevel.NOT_APPLICABLE,
                steps = listOf("Review security deposit clause."),
                facts = listOf("Rent is fixed for 12 months."),
                questions = emptyList(),
                isSampleDemo = false,
                modelUsed = "gemini-4-hydrogen",
                mode = ClarityMode.DECISION,
                verdict = "Recommended: Option B",
                score = 88
            )
        })
        val viewModel = BridgeViewModel("user-1", repo, historyRepo)

        viewModel.onModeSelected(ClarityMode.DECISION)
        viewModel.onTextChanged("Should I sign Option A or Option B lease?")
        viewModel.onLanguageSelected(BridgeLanguage.TELUGU)
        viewModel.submitForClarity()
        advanceUntilIdle()

        val state = viewModel.uiState.value.analysisState
        assertTrue(state is AnalysisUiState.Success)
        val result = (state as AnalysisUiState.Success).result
        assertEquals(88, result.score)
        assertFalse(result.isSampleDemo)

        assertEquals(1, viewModel.uiState.value.savedHistory.size)
        val savedId = viewModel.uiState.value.savedHistory.first().id
        viewModel.deleteHistoryRecord(savedId)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.savedHistory.size)
    }

    @Test
    fun `service failure preserves user input and does not substitute demo data`() = runTest {
        val repo = FakeBridgeAiRepository(analyzeHandler = {
            throw BridgeAiException.ServiceUnavailable()
        })
        val viewModel = BridgeViewModel("user-1", repo, InMemoryBridgeHistoryRepository())

        val originalPrompt = "My basement has 2 inches of standing water after the storm."
        viewModel.onTextChanged(originalPrompt)
        viewModel.submitForClarity()
        advanceUntilIdle()

        val ui = viewModel.uiState.value
        assertEquals(originalPrompt, ui.inputText)
        assertTrue(ui.analysisState is AnalysisUiState.Error)
    }

    @Test
    fun `duplicate submission while loading is ignored`() = runTest {
        val gate = CompletableDeferred<BridgeResult>()
        val repo = FakeBridgeAiRepository(analyzeHandler = { gate.await() })
        val viewModel = BridgeViewModel("user-1", repo, InMemoryBridgeHistoryRepository())

        viewModel.onTextChanged("Check this notice")
        viewModel.submitForClarity()
        viewModel.submitForClarity()
        advanceUntilIdle()

        assertEquals(1, repo.callCount)
        assertTrue(viewModel.uiState.value.analysisState is AnalysisUiState.Loading)

        gate.complete(
            BridgeResult(
                title = "Done",
                summary = "Completed.",
                urgency = UrgencyLevel.LOW,
                steps = emptyList(),
                facts = emptyList(),
                questions = emptyList()
            )
        )
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.analysisState is AnalysisUiState.Success)
    }

    @Test
    fun `chat streams grounded reply and persists turns`() = runTest {
        val historyRepo = InMemoryBridgeHistoryRepository()
        val repo = FakeBridgeAiRepository()
        val viewModel = BridgeViewModel("user-1", repo, historyRepo)

        viewModel.onChatTierSelected(ChatModelTier.DEEP)
        viewModel.onToggleChatSearch()
        viewModel.onChatDraftChanged("Explain tide pools")
        viewModel.sendChatMessage()
        advanceUntilIdle()

        val messages = viewModel.uiState.value.chatMessages
        assertEquals(2, messages.size)
        assertEquals("user", messages[0].role)
        assertEquals("model", messages[1].role)
        assertTrue(messages[1].content.contains("Hello grounded answer"))
        assertEquals(1, messages[1].groundingSources.size)

        viewModel.clearChatHistory()
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.chatMessages.size)
    }

    @Test
    fun `image studio surfaces real error when model fails and succeeds with bitmap`() = runTest {
        val failingRepo = FakeBridgeAiRepository(
            imageHandler = { _, _, _ -> throw BridgeAiException.QuotaExceeded() }
        )
        val failVm = BridgeViewModel("user-1", failingRepo, InMemoryBridgeHistoryRepository())
        failVm.onStudioPromptChanged("Creamy strawberry bridge")
        failVm.generateOrEditStudioImage()
        advanceUntilIdle()
        assertTrue(failVm.uiState.value.studioState is StudioUiState.Error)

        val okRepo = FakeBridgeAiRepository()
        val okVm = BridgeViewModel("user-1", okRepo, InMemoryBridgeHistoryRepository())
        okVm.onStudioPromptChanged("Creamy strawberry bridge")
        okVm.generateOrEditStudioImage()
        advanceUntilIdle()
        assertTrue(okVm.uiState.value.studioState is StudioUiState.Success)
    }

    @Test
    fun `live voice session connects captures transcripts and closes cleanly`() = runTest {
        val repo = FakeBridgeAiRepository()
        val viewModel = BridgeViewModel("user-1", repo, InMemoryBridgeHistoryRepository())

        viewModel.onLiveModeSelected(LiveVoiceMode.TRANSLATION)
        viewModel.onLiveLanguageSelected(BridgeLanguage.SPANISH)
        viewModel.startLiveSession()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.liveConnectionState is LiveConnectionState.Active)
        assertEquals(2, viewModel.uiState.value.liveTranscripts.size)

        viewModel.stopLiveSession()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.liveConnectionState is LiveConnectionState.Idle)
        assertTrue(repo.liveStopCalled)
    }

    @Test
    fun `recording state transitions and permission denied state work cleanly`() = runTest {
        val repo = FakeBridgeAiRepository()
        val viewModel = BridgeViewModel("user-1", repo, InMemoryBridgeHistoryRepository())

        viewModel.onAudioRecordingStarted()
        assertTrue(viewModel.uiState.value.recordingState is RecordingUiState.Recording)

        val clip = AudioAttachment(
            filePath = "/tmp/test.m4a",
            fileName = "test.m4a",
            mimeType = "audio/mp4",
            sizeBytes = 12_000L,
            durationMs = 4500L
        )
        viewModel.onAudioRecorded(clip)
        assertTrue(viewModel.uiState.value.recordingState is RecordingUiState.Idle)
        assertEquals(clip, viewModel.uiState.value.audioAttachment)

        viewModel.removeAudio()
        assertEquals(null, viewModel.uiState.value.audioAttachment)

        viewModel.onAudioPermissionDenied(permanentlyDenied = true)
        val denied = viewModel.uiState.value.recordingState as RecordingUiState.PermissionDenied
        assertTrue(denied.permanentlyDenied)
    }

    @Test
    fun `camera permission denied and captured image attachment update state cleanly`() = runTest {
        val repo = FakeBridgeAiRepository()
        val viewModel = BridgeViewModel("user-1", repo, InMemoryBridgeHistoryRepository())

        viewModel.onCameraPermissionDenied(permanentlyDenied = false)
        val denied = viewModel.uiState.value.cameraState as CameraUiState.PermissionDenied
        assertFalse(denied.permanentlyDenied)

        val photo = ImageAttachment(
            uriString = "file:///tmp/capture_1.jpg",
            fileName = "capture_1.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 42_000L,
            bitmap = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        )
        viewModel.onImageAttached(photo)
        assertTrue(viewModel.uiState.value.cameraState is CameraUiState.Idle)
        assertEquals(photo, viewModel.uiState.value.imageAttachment)

        viewModel.submitForClarity()
        advanceUntilIdle()
        assertEquals(photo, repo.lastRequest?.image)
    }

    @Test
    fun `invalid personal API key shows validation error and does not save`() = runTest {
        val store = InMemoryApiKeyStore()
        val viewModel = BridgeViewModel(
            userId = "user-1",
            aiRepository = FakeBridgeAiRepository(),
            historyRepository = InMemoryBridgeHistoryRepository(),
            apiKeyStore = store
        )

        assertNotNull(ApiKeyValidator.validate(""))
        assertNotNull(ApiKeyValidator.validate("short"))
        assertNotNull(ApiKeyValidator.validate("AIza key with spaces 12345"))
        assertNull(ApiKeyValidator.validate("AIzaSyTestExampleKey9876"))

        viewModel.saveCustomApiKey("too-short")
        assertNotNull(viewModel.uiState.value.apiKeyFeedbackError)
        assertFalse(viewModel.uiState.value.customApiKeyConfig.hasKey)
        assertFalse(store.load("user-1").hasKey)
    }

    @Test
    fun `saving toggling and clearing personal API key persists per user and updates state`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val store = SharedPrefsApiKeyStore(context)
        store.clear("user-1")
        store.clear("user-2")

        val viewModel = BridgeViewModel(
            userId = "user-1",
            aiRepository = FakeBridgeAiRepository(),
            historyRepository = InMemoryBridgeHistoryRepository(),
            apiKeyStore = store
        )

        viewModel.saveCustomApiKey("  AIzaSyDemoPersonalKey1234  ")
        val saved = viewModel.uiState.value.customApiKeyConfig
        assertTrue(saved.isActive)
        assertEquals("AIzaSyDemoPersonalKey1234", saved.apiKey)
        assertEquals("AIza••••1234", saved.maskedPreview())
        assertEquals(saved, store.load("user-1"))
        assertFalse(store.load("user-2").hasKey)
        assertNull(viewModel.uiState.value.apiKeyFeedbackError)

        viewModel.setCustomApiKeyEnabled(false)
        assertTrue(viewModel.uiState.value.customApiKeyConfig.hasKey)
        assertFalse(viewModel.uiState.value.customApiKeyConfig.isActive)

        viewModel.setCustomApiKeyEnabled(true)
        assertTrue(viewModel.uiState.value.customApiKeyConfig.isActive)

        viewModel.clearCustomApiKey()
        assertFalse(viewModel.uiState.value.customApiKeyConfig.hasKey)
        assertFalse(store.load("user-1").hasKey)
    }

    @Test
    fun `repository serviceInfo switches cleanly between Built-in AI and Personal Key`() {
        var config = CustomApiKeyConfig()
        val repo = FirebaseBridgeAiRepository(apiKeyConfigProvider = { config })

        val defaultInfo = repo.serviceInfo()
        assertFalse(defaultInfo.usingCustomApiKey)
        assertEquals("Firebase AI Logic (Google Gemini)", defaultInfo.providerName)
        assertNull(defaultInfo.maskedCustomApiKey)

        config = CustomApiKeyConfig(apiKey = "AIzaSyDemoPersonalKey9876", isEnabled = true)
        val personalInfo = repo.serviceInfo()
        assertTrue(personalInfo.usingCustomApiKey)
        assertEquals("Personal Gemini API Key", personalInfo.providerName)
        assertEquals("AIza••••9876", personalInfo.maskedCustomApiKey)
    }
}
