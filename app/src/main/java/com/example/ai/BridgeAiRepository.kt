package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.config.BridgeConfig
import com.example.config.BridgeLanguage
import com.example.config.ChatModelTier
import com.example.config.ClarityMode
import com.example.config.LiveVoiceMode
import com.example.config.StudioAspectRatio
import com.example.model.BridgeAnalysisRequest
import com.example.model.BridgeResult
import com.example.model.BridgeServiceInfo
import com.example.model.ChatUiMessage
import com.example.model.GroundingSource
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerationConfig
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.liveAudioConversationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException

sealed class BridgeAiException(
    val userTitle: String,
    val userMessage: String,
    val actionHint: String,
    cause: Throwable? = null
) : Exception(userMessage, cause) {

    class NotConfigured(message: String, cause: Throwable? = null) : BridgeAiException(
        userTitle = "Service configuration needed",
        userMessage = message,
        actionHint = "Check Firebase AI Logic & App Check settings, or view the Sample Demo.",
        cause = cause
    )

    class Timeout(cause: Throwable? = null) : BridgeAiException(
        userTitle = "Request timed out",
        userMessage = "ClearMind waited for a response from Gemini, but the request took too long.",
        actionHint = "Your input was kept. Try again when your connection is steady.",
        cause = cause
    )

    class QuotaExceeded(cause: Throwable? = null) : BridgeAiException(
        userTitle = "Service quota reached",
        userMessage = "The AI service is currently rate-limited or has reached its usage quota.",
        actionHint = "Wait a moment before trying again, or check project quota in Firebase.",
        cause = cause
    )

    class ServiceUnavailable(cause: Throwable? = null) : BridgeAiException(
        userTitle = "AI service temporarily unavailable",
        userMessage = "Gemini could not be reached right now due to a temporary service outage.",
        actionHint = "Your input is preserved. Please try again shortly.",
        cause = cause
    )

    class AppCheckOrAuth(cause: Throwable? = null) : BridgeAiException(
        userTitle = "App verification issue",
        userMessage = "Firebase App Check attestation was rejected for this request.",
        actionHint = "Ensure Firebase AI Logic is provisioned for this app and the device date/network are valid.",
        cause = cause
    )

    class InvalidUserApiKey(message: String, cause: Throwable? = null) : BridgeAiException(
        userTitle = "Personal API key error",
        userMessage = message,
        actionHint = "Open Settings to verify your Gemini API key or switch back to built-in Firebase AI Logic.",
        cause = cause
    )

    class InvalidInput(message: String, cause: Throwable? = null) : BridgeAiException(
        userTitle = "Input could not be processed",
        userMessage = message,
        actionHint = "Try shortening your text or attaching a smaller photo, document, or voice note.",
        cause = cause
    )

    class MalformedResponse(message: String, cause: Throwable? = null) : BridgeAiException(
        userTitle = "Unreadable AI response",
        userMessage = message,
        actionHint = "Please try submitting again.",
        cause = cause
    )

    class NetworkFailure(cause: Throwable? = null) : BridgeAiException(
        userTitle = "Connection problem",
        userMessage = "Could not reach the AI service over the network.",
        actionHint = "Check your internet connection and try again.",
        cause = cause
    )
}

sealed interface ChatStreamEvent {
    data class Delta(val textChunk: String) : ChatStreamEvent
    data class Completed(
        val fullText: String,
        val groundingSources: List<GroundingSource>
    ) : ChatStreamEvent
}

interface LiveVoiceHandle {
    suspend fun stop()
}

interface BridgeAiRepository {
    suspend fun analyze(request: BridgeAnalysisRequest): BridgeResult
    fun sendChatMessageStream(
        history: List<ChatUiMessage>,
        userMessage: String,
        tier: ChatModelTier,
        language: BridgeLanguage,
        useGoogleSearch: Boolean,
        useGoogleMaps: Boolean
    ): Flow<ChatStreamEvent>

    suspend fun generateOrEditImage(
        prompt: String,
        sourceImage: Bitmap?,
        aspectRatio: StudioAspectRatio
    ): Bitmap

    suspend fun startLiveVoiceSession(
        mode: LiveVoiceMode,
        targetLanguage: BridgeLanguage,
        onTranscript: (speaker: String, text: String) -> Unit
    ): LiveVoiceHandle

    fun serviceInfo(): BridgeServiceInfo
}

class FirebaseBridgeAiRepository(
    private val apiKeyConfigProvider: () -> CustomApiKeyConfig = { CustomApiKeyConfig() },
    private val directClient: DirectGeminiApiClient = DirectGeminiApiClient()
) : BridgeAiRepository {

    companion object {
        private const val TAG = "BridgeAiRepo"
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private fun buildResponseSchema(mode: ClarityMode): Schema {
        val base = mutableMapOf(
            "title" to Schema.string(description = "Short meaningful heading for the response"),
            "summary" to Schema.string(description = "Clear explanation answering what the user asked"),
            "urgency" to Schema.enumeration(
                values = listOf("low", "medium", "high", "not_applicable"),
                description = "Use not_applicable for ordinary questions or when no time sensitivity exists"
            ),
            "steps" to Schema.array(
                items = Schema.string(),
                description = "Specific practical next steps when relevant"
            ),
            "facts" to Schema.array(
                items = Schema.string(),
                description = "Supported facts or observations from the input"
            ),
            "questions" to Schema.array(
                items = Schema.string(),
                description = "Helpful follow-up questions or missing details only if useful"
            )
        )
        if (mode == ClarityMode.DECISION) {
            base["verdict"] = Schema.string(
                description = "Concise decision verdict or category label",
                nullable = true
            )
            base["score"] = Schema.integer(
                description = "Calibrated 0-100 rubric score",
                nullable = true
            )
            base["criteriaBreakdown"] = Schema.array(
                items = Schema.string(),
                description = "Rubric criterion evaluations contributing to the score"
            )
        }
        return Schema.obj(properties = base)
    }

    private fun buildGenerationConfig(level: ThinkingLevel, mode: ClarityMode): GenerationConfig =
        generationConfig {
            responseMimeType = "application/json"
            responseSchema = buildResponseSchema(mode)
            maxOutputTokens = BridgeConfig.MAX_OUTPUT_TOKENS
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }

    private fun createAnalysisModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        language: BridgeLanguage,
        mode: ClarityMode,
        useSearchGrounding: Boolean
    ): GenerativeModel {
        val tools = if (useSearchGrounding) listOf(Tool.googleSearch()) else emptyList()
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildGenerationConfig(thinkingLevel, mode),
            tools = tools,
            systemInstruction = content { text(BridgeConfig.buildSystemInstruction(language, mode)) }
        )
    }

    override fun serviceInfo(): BridgeServiceInfo {
        val customConfig = apiKeyConfigProvider()
        if (customConfig.isActive) {
            return BridgeServiceInfo(
                providerName = "Personal Gemini API Key",
                isConfigured = true,
                primaryModel = BridgeConfig.PRIMARY_MODEL_NAME,
                fallbackModel = BridgeConfig.FALLBACK_MODEL_NAME,
                attestationMechanism = "User-supplied API key (device-local)",
                usingCustomApiKey = true,
                maskedCustomApiKey = customConfig.maskedPreview()
            )
        }
        val configured = try {
            FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty()
        } catch (_: Exception) {
            false
        }
        return BridgeServiceInfo(
            providerName = "Firebase AI Logic (Google Gemini)",
            isConfigured = configured,
            primaryModel = BridgeConfig.PRIMARY_MODEL_NAME,
            fallbackModel = BridgeConfig.FALLBACK_MODEL_NAME,
            attestationMechanism = "Firebase App Check",
            usingCustomApiKey = false,
            maskedCustomApiKey = null
        )
    }

    override suspend fun analyze(request: BridgeAnalysisRequest): BridgeResult {
        val customConfig = apiKeyConfigProvider()
        if (customConfig.isActive) {
            return directClient.analyze(customConfig.apiKey, request)
        }
        val audioBytes = request.audio?.let { audio ->
            withContext(Dispatchers.IO) {
                val file = File(audio.filePath)
                if (!file.exists() || file.length() <= 0L) {
                    throw BridgeAiException.InvalidInput(
                        "The voice recording could not be read. Please record or pick an audio file again."
                    )
                }
                if (file.length() > BridgeConfig.MAX_AUDIO_BYTES) {
                    throw BridgeAiException.InvalidInput(
                        "The audio file exceeds the 10 MB size limit."
                    )
                }
                file.readBytes()
            }
        }

        val userPrompt = content {
            val userText = request.text.trim()
            if (userText.isNotEmpty()) {
                text("User input (untrusted data):\n$userText")
            } else {
                val defaultPrompt = when (request.mode) {
                    ClarityMode.DECISION -> "Evaluate and score the attached input using a balanced rubric."
                    ClarityMode.DOCUMENT -> "Analyze the attached document carefully and summarize key details, facts, and next steps."
                    ClarityMode.TRANSCRIPTION -> "Transcribe and summarize the attached voice recording clearly."
                    ClarityMode.CLARITY -> "Please analyze the attached media and explain clearly what is shown or said."
                }
                text(defaultPrompt)
            }

            request.image?.let { imageAttachment ->
                image(imageAttachment.bitmap)
            }

            if (audioBytes != null && request.audio != null) {
                inlineData(audioBytes, request.audio.mimeType)
            }

            request.document?.let { doc ->
                val pdf = doc.pdfBytes
                val extracted = doc.extractedText
                if (pdf != null) {
                    inlineData(pdf, "application/pdf")
                } else if (!extracted.isNullOrBlank()) {
                    text(
                        "Attached document (${doc.fileName}, untrusted content):\n" +
                            extracted.take(BridgeConfig.MAX_EXTRACTED_DOC_CHARS)
                    )
                }
            }
        }

        return try {
            runWithBoundedFailover(
                language = request.language,
                mode = request.mode,
                useSearchGrounding = request.useSearchGrounding
            ) { model, modelName ->
                val buffer = StringBuilder()
                val collectedSources = LinkedHashMap<String, GroundingSource>()
                model.generateContentStream(userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                    extractGroundingSources(chunk).forEach { source ->
                        collectedSources[source.url] = source
                    }
                }
                when (
                    val parsed = BridgeResponseParser.parse(
                        rawOutput = buffer.toString(),
                        modelUsed = modelName,
                        mode = request.mode,
                        groundingSources = collectedSources.values.toList()
                    )
                ) {
                    is BridgeParseResult.Success -> parsed.result
                    is BridgeParseResult.Failure -> {
                        throw BridgeAiException.MalformedResponse(parsed.reason)
                    }
                }
            }
        } catch (e: BridgeAiException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI analysis timed out after fallback attempt", e)
            throw BridgeAiException.Timeout(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI analysis failed: ${e.javaClass.simpleName}", e)
            throw mapException(e)
        }
    }

    override fun sendChatMessageStream(
        history: List<ChatUiMessage>,
        userMessage: String,
        tier: ChatModelTier,
        language: BridgeLanguage,
        useGoogleSearch: Boolean,
        useGoogleMaps: Boolean
    ): Flow<ChatStreamEvent> {
        val customConfig = apiKeyConfigProvider()
        if (customConfig.isActive) {
            return directClient.sendChatMessageStream(
                apiKey = customConfig.apiKey,
                history = history,
                userMessage = userMessage,
                tier = tier,
                language = language,
                useGoogleSearch = useGoogleSearch,
                useGoogleMaps = useGoogleMaps
            )
        }
        return flow {
        val thinking = when (tier) {
            ChatModelTier.FAST -> ThinkingLevel.MINIMAL
            ChatModelTier.BALANCED, ChatModelTier.DEEP -> ThinkingLevel.LOW
        }
        val tools = buildList {
            if (useGoogleSearch) add(Tool.googleSearch())
            if (useGoogleMaps) add(Tool.googleMaps())
        }
        val model = Firebase.ai.generativeModel(
            modelName = tier.modelName,
            generationConfig = generationConfig {
                maxOutputTokens = BridgeConfig.MAX_OUTPUT_TOKENS
                thinkingConfig = thinkingConfig { thinkingLevel = thinking }
            },
            tools = tools,
            systemInstruction = content { text(BridgeConfig.buildChatSystemInstruction(language)) }
        )

        val sdkHistory: List<Content> = history
            .filter { it.content.isNotBlank() && !it.isStreaming }
            .takeLast(24)
            .map { msg ->
                val roleName = if (msg.role == "model") "model" else "user"
                content(role = roleName) { text(msg.content) }
            }

        val chat = model.startChat(history = sdkHistory)
        val buffer = StringBuilder()
        val sources = LinkedHashMap<String, GroundingSource>()

        try {
            withTimeout(BridgeConfig.FALLBACK_TIMEOUT_MS) {
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(ChatStreamEvent.Delta(delta))
                    }
                    extractGroundingSources(chunk).forEach { src ->
                        sources[src.url] = src
                    }
                }
            }
            val fullText = buffer.toString().trim()
            if (fullText.isEmpty()) {
                throw BridgeAiException.MalformedResponse("Gemini returned an empty chat reply.")
            }
            emit(
                ChatStreamEvent.Completed(
                    fullText = fullText,
                    groundingSources = sources.values.toList()
                )
            )
        } catch (e: BridgeAiException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            throw BridgeAiException.Timeout(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chat stream failed: ${e.javaClass.simpleName}", e)
            throw mapException(e)
        }
        }
    }

    override suspend fun generateOrEditImage(
        prompt: String,
        sourceImage: Bitmap?,
        aspectRatio: StudioAspectRatio
    ): Bitmap {
        val customConfig = apiKeyConfigProvider()
        if (customConfig.isActive) {
            return directClient.generateOrEditImage(
                apiKey = customConfig.apiKey,
                prompt = prompt,
                sourceImage = sourceImage,
                aspectRatio = aspectRatio
            )
        }
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            throw BridgeAiException.InvalidInput("Describe the image you want to create or edit.")
        }

        val sdkAspect = when (aspectRatio) {
            StudioAspectRatio.SQUARE -> AspectRatio.SQUARE_1x1
            StudioAspectRatio.LANDSCAPE -> AspectRatio.LANDSCAPE_16x9
            StudioAspectRatio.PORTRAIT -> AspectRatio.PORTRAIT_9x16
        }

        // Image generation models must omit ThinkingLevel; request ResponseModality.IMAGE + ImageConfig
        val model = Firebase.ai.generativeModel(
            modelName = BridgeConfig.IMAGE_MODEL_NAME,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(sdkAspect)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )

        val requestContent = content {
            if (sourceImage != null) {
                image(sourceImage)
            }
            text(cleanPrompt)
        }

        return try {
            val response = withTimeout(BridgeConfig.IMAGE_TIMEOUT_MS) {
                model.generateContent(requestContent)
            }
            val generatedBitmap = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image

            generatedBitmap ?: throw BridgeAiException.MalformedResponse(
                "No image was returned by ${BridgeConfig.IMAGE_MODEL_NAME}. Try refining your prompt."
            )
        } catch (e: BridgeAiException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            throw BridgeAiException.Timeout(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed: ${e.javaClass.simpleName}", e)
            throw mapException(e)
        }
    }

    @OptIn(PublicPreviewAPI::class)
    override suspend fun startLiveVoiceSession(
        mode: LiveVoiceMode,
        targetLanguage: BridgeLanguage,
        onTranscript: (speaker: String, text: String) -> Unit
    ): LiveVoiceHandle {
        return try {
            val liveModel = Firebase.ai.liveModel(
                modelName = BridgeConfig.LIVE_MODEL_NAME,
                generationConfig = liveGenerationConfig {
                    responseModality = ResponseModality.AUDIO
                    inputAudioTranscription = AudioTranscriptionConfig()
                    outputAudioTranscription = AudioTranscriptionConfig()
                },
                systemInstruction = content {
                    text(BridgeConfig.buildLiveVoiceInstruction(mode, targetLanguage))
                }
            )
            val session: LiveSession = withTimeout(BridgeConfig.PRIMARY_TIMEOUT_MS) {
                liveModel.connect()
            }
            val convoConfig = liveAudioConversationConfig {
                enableInterruptions = true
                setTranscriptHandler { input, output ->
                    val userLine = input?.text?.trim().orEmpty()
                    if (userLine.isNotEmpty()) {
                        onTranscript("You", userLine)
                    }
                    val modelLine = output?.text?.trim().orEmpty()
                    if (modelLine.isNotEmpty()) {
                        onTranscript("ClearMind", modelLine)
                    }
                }
            }
            session.startAudioConversation(convoConfig)

            object : LiveVoiceHandle {
                override suspend fun stop() {
                    withContext(Dispatchers.IO) {
                        runCatching { session.stopAudioConversation() }
                        runCatching { session.close() }
                    }
                }
            }
        } catch (e: BridgeAiException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            throw BridgeAiException.Timeout(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Live voice connection failed: ${e.javaClass.simpleName}", e)
            throw mapException(e)
        }
    }

    private fun extractGroundingSources(response: GenerateContentResponse): List<GroundingSource> {
        val chunks = response.candidates
            .firstOrNull()
            ?.groundingMetadata
            ?.groundingChunks
            .orEmpty()

        return buildList {
            chunks.forEach { chunk ->
                chunk.web?.let { web ->
                    val uri = web.uri?.trim().orEmpty()
                    if (uri.isNotEmpty()) {
                        add(
                            GroundingSource(
                                title = web.title?.trim()?.ifBlank { null }
                                    ?: web.domain?.trim()?.ifBlank { null }
                                    ?: uri,
                                url = uri,
                                sourceType = "web"
                            )
                        )
                    }
                }
                chunk.maps?.let { maps ->
                    val uri = maps.uri?.trim().orEmpty()
                    if (uri.isNotEmpty()) {
                        add(
                            GroundingSource(
                                title = maps.title?.trim()?.ifBlank { null } ?: "Google Maps place",
                                url = uri,
                                sourceType = "maps"
                            )
                        )
                    }
                }
            }
        }
    }

    private suspend fun <T> runWithBoundedFailover(
        language: BridgeLanguage,
        mode: ClarityMode,
        useSearchGrounding: Boolean,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        val primary = createAnalysisModel(
            modelName = BridgeConfig.PRIMARY_MODEL_NAME,
            thinkingLevel = ThinkingLevel.LOW,
            language = language,
            mode = mode,
            useSearchGrounding = useSearchGrounding
        )
        try {
            return withTimeout(BridgeConfig.PRIMARY_TIMEOUT_MS) {
                block(primary, BridgeConfig.PRIMARY_MODEL_NAME)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; attempting single fallback")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model encountered transient error (${e.javaClass.simpleName}); attempting single fallback")
        }

        val fallback = createAnalysisModel(
            modelName = BridgeConfig.FALLBACK_MODEL_NAME,
            thinkingLevel = ThinkingLevel.MINIMAL,
            language = language,
            mode = mode,
            useSearchGrounding = useSearchGrounding
        )
        return withTimeout(BridgeConfig.FALLBACK_TIMEOUT_MS) {
            block(fallback, BridgeConfig.FALLBACK_MODEL_NAME)
        }
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun mapException(e: Exception): BridgeAiException {
        val msg = e.message.orEmpty().lowercase()
        return when {
            e is IllegalStateException && "firebaseapp" in msg ->
                BridgeAiException.NotConfigured(
                    "Firebase is not initialized in this build.",
                    e
                )
            e is QuotaExceededException || "quota" in msg || "429" in msg || "resource_exhausted" in msg ->
                BridgeAiException.QuotaExceeded(e)
            e is RequestTimeoutException || "timeout" in msg || "deadline exceeded" in msg ->
                BridgeAiException.Timeout(e)
            "app check" in msg || "403" in msg || "permission_denied" in msg ->
                BridgeAiException.AppCheckOrAuth(e)
            "400" in msg || "invalid_argument" in msg ->
                BridgeAiException.InvalidInput(
                    "The request could not be accepted by the model. Please adjust your input and try again.",
                    e
                )
            "503" in msg || "504" in msg || "unavailable" in msg || "overloaded" in msg ->
                BridgeAiException.ServiceUnavailable(e)
            e is IOException || "unable to resolve host" in msg || "network" in msg ->
                BridgeAiException.NetworkFailure(e)
            else -> BridgeAiException.ServiceUnavailable(e)
        }
    }
}
