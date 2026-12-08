package com.example

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.ai.ApiKeyStore
import com.example.ai.BridgeAiRepository
import com.example.ai.ChatStreamEvent
import com.example.ai.InMemoryApiKeyStore
import com.example.ai.LiveVoiceHandle
import com.example.config.BridgeLanguage
import com.example.config.ChatModelTier
import com.example.config.LiveVoiceMode
import com.example.config.StudioAspectRatio
import com.example.data.InMemoryBridgeHistoryRepository
import com.example.model.BridgeAnalysisRequest
import com.example.model.BridgeResult
import com.example.model.BridgeServiceInfo
import com.example.model.ChatUiMessage
import com.example.model.UrgencyLevel
import com.example.ui.AuthScreen
import com.example.ui.BridgeRoute
import com.example.ui.BridgeViewModel
import com.example.ui.theme.BridgeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BridgeUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createFakeRepo(
        result: BridgeResult = BridgeResult(
            title = "Plain Answer",
            summary = "Here is a straightforward explanation.",
            urgency = UrgencyLevel.NOT_APPLICABLE,
            steps = listOf("Verify the date on your calendar."),
            facts = listOf("No urgent deadline was found."),
            questions = emptyList()
        ),
        apiKeyStore: ApiKeyStore = InMemoryApiKeyStore(),
        userId: String = "user-1"
    ): BridgeAiRepository = object : BridgeAiRepository {
        override suspend fun analyze(request: BridgeAnalysisRequest): BridgeResult = result

        override fun sendChatMessageStream(
            history: List<ChatUiMessage>,
            userMessage: String,
            tier: ChatModelTier,
            language: BridgeLanguage,
            useGoogleSearch: Boolean,
            useGoogleMaps: Boolean
        ): Flow<ChatStreamEvent> = flow {
            emit(ChatStreamEvent.Completed("Reply: $userMessage", emptyList()))
        }

        override suspend fun generateOrEditImage(
            prompt: String,
            sourceImage: Bitmap?,
            aspectRatio: StudioAspectRatio
        ): Bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)

        override suspend fun startLiveVoiceSession(
            mode: LiveVoiceMode,
            targetLanguage: BridgeLanguage,
            onTranscript: (speaker: String, text: String) -> Unit
        ): LiveVoiceHandle = object : LiveVoiceHandle {
            override suspend fun stop() {}
        }

        override fun serviceInfo(): BridgeServiceInfo {
            val custom = apiKeyStore.load(userId)
            return if (custom.isActive) {
                BridgeServiceInfo(
                    providerName = "Personal Gemini API Key",
                    isConfigured = true,
                    primaryModel = "gemini-4-hydrogen",
                    fallbackModel = "gemini-3.5-flash-lite",
                    attestationMechanism = "User-supplied API key (device-local)",
                    usingCustomApiKey = true,
                    maskedCustomApiKey = custom.maskedPreview()
                )
            } else {
                BridgeServiceInfo(
                    providerName = "Firebase AI Logic (Google Gemini)",
                    isConfigured = true,
                    primaryModel = "gemini-4-hydrogen",
                    fallbackModel = "gemini-3.5-flash-lite",
                    attestationMechanism = "Firebase App Check"
                )
            }
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun `renders cleanly on small 320dp phone with bottom bar and hides Gemini connected banner`() {
        val viewModel = BridgeViewModel("user-1", createFakeRepo(), InMemoryBridgeHistoryRepository())
        composeRule.setContent {
            BridgeTheme {
                BridgeRoute(viewModel = viewModel, userDisplayName = "Alex Rivera", userEmail = "alex@example.com")
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("brain_background_art").assertIsDisplayed()
        composeRule.onNodeWithText("ClearMind").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Open ClearMind settings and configuration")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("situation_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("take_photo_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("find_clarity_button").performScrollTo().assertIsDisplayed()

        assertEquals(0, composeRule.onAllNodesWithText("Gemini connected").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Bridge").fetchSemanticsNodes().size)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp")
    fun `renders navigation rail and two-column desktop layout without copy button`() {
        val viewModel = BridgeViewModel("user-1", createFakeRepo(), InMemoryBridgeHistoryRepository())
        composeRule.setContent {
            BridgeTheme {
                BridgeRoute(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("side_nav_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("situation_input").performScrollTo().performTextInput("Why does tea cool down?")
        composeRule.onNodeWithTag("find_clarity_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("result_success_state").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("live_ai_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("result_title").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("history_section").performScrollTo().assertIsDisplayed()

        assertEquals(0, composeRule.onAllNodesWithText("Moderate urgency").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Copy").fetchSemanticsNodes().size)
    }

    @Test
    fun `can navigate across Chat, Studio, and Live tabs`() {
        val viewModel = BridgeViewModel("user-1", createFakeRepo(), InMemoryBridgeHistoryRepository())
        composeRule.setContent {
            BridgeTheme {
                BridgeRoute(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_chat").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_search_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_maps_chip").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_studio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_take_photo_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_generate_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_live").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_start_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `empty submission shows validation feedback and demo sample shows Demo badge`() {
        val viewModel = BridgeViewModel("user-1", createFakeRepo(), InMemoryBridgeHistoryRepository())
        composeRule.setContent {
            BridgeTheme {
                BridgeRoute(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("find_clarity_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("input_validation_error").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("demo_sample_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("demo_badge").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `settings sheet shows Google account and AI configuration without API key`() {
        val viewModel = BridgeViewModel("user-1", createFakeRepo(), InMemoryBridgeHistoryRepository())
        composeRule.setContent {
            BridgeTheme {
                BridgeRoute(viewModel = viewModel, userEmail = "alex@example.com")
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("sign_out_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("AI Service Configuration").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Not embedded (managed via App Check)").performScrollTo().assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("AIza").fetchSemanticsNodes().size)
    }

    @Test
    fun `auth screen renders both Sign In and Create Account registration flow`() {
        composeRule.setContent {
            BridgeTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()

        // Default Sign In state
        composeRule.onNodeWithTag("auth_mode_signin").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_mode_register").assertIsDisplayed()
        composeRule.onNodeWithTag("google_signin_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sign in with Google").assertIsDisplayed()

        // Switch to Create Account / Register via inline link
        composeRule.onNodeWithTag("switch_to_register_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("register_heading").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("register_name_input").performScrollTo().performTextInput("Samira Patel")
        composeRule.onNodeWithTag("register_lang_telugu").performScrollTo().performClick()
        composeRule.onNodeWithTag("google_register_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Register with Google").assertIsDisplayed()

        // Switch back to Sign In
        composeRule.onNodeWithTag("switch_to_signin_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_signin_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `camera permission denied banner displays retry and settings actions`() {
        val viewModel = BridgeViewModel("user-1", createFakeRepo(), InMemoryBridgeHistoryRepository())
        composeRule.setContent {
            BridgeTheme {
                BridgeRoute(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        viewModel.onCameraPermissionDenied(permanentlyDenied = false)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("camera_permission_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("camera_retry_permission_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("camera_open_settings_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `settings personal API key slot validates saves toggles and clears key`() {
        val apiKeyStore = InMemoryApiKeyStore()
        val repo = createFakeRepo(apiKeyStore = apiKeyStore, userId = "user-1")
        val viewModel = BridgeViewModel(
            userId = "user-1",
            aiRepository = repo,
            historyRepository = InMemoryBridgeHistoryRepository(),
            apiKeyStore = apiKeyStore
        )

        composeRule.setContent {
            BridgeTheme {
                BridgeRoute(viewModel = viewModel, userEmail = "alex@example.com")
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_button").performClick()
        composeRule.waitForIdle()

        // Initially Built-in AI mode
        composeRule.onNodeWithTag("settings_custom_api_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Built-in AI").performScrollTo().assertIsDisplayed()

        // Invalid short key shows feedback error
        composeRule.onNodeWithTag("settings_custom_api_key_input").performScrollTo().performTextInput("short")
        composeRule.onNodeWithTag("settings_save_api_key_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_api_key_error").performScrollTo().assertIsDisplayed()

        // Enter a valid-format key and save
        viewModel.saveCustomApiKey("AIzaSyPersonalTestKey5678")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Personal Key").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_use_custom_key_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Personal (AIza••••5678)").performScrollTo().assertIsDisplayed()

        // Toggle off switches back to Built-in AI without deleting saved key
        composeRule.onNodeWithTag("settings_use_custom_key_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Built-in AI").performScrollTo().assertIsDisplayed()

        // Remove saved key clears slot cleanly
        composeRule.onNodeWithTag("settings_clear_api_key_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("Personal (AIza••••5678)").fetchSemanticsNodes().size)
    }
}
