package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.config.BridgeConfig
import com.example.config.BridgeLanguage
import com.example.config.ChatModelTier
import com.example.config.ClarityMode
import com.example.config.StudioAspectRatio
import com.example.model.BridgeAnalysisRequest
import com.example.model.BridgeResult
import com.example.model.ChatUiMessage
import com.example.model.GroundingSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class DirectGeminiApiClient {

    companion object {
        private const val TAG = "DirectGeminiApi"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    }

    suspend fun analyze(
        apiKey: String,
        request: BridgeAnalysisRequest
    ): BridgeResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw BridgeAiException.InvalidUserApiKey("Your personal Gemini API key is empty.")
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

        val parts = JSONArray().apply {
            val userText = request.text.trim()
            val promptLine = if (userText.isNotEmpty()) {
                "User input (untrusted data):\n$userText"
            } else {
                when (request.mode) {
                    ClarityMode.DECISION -> "Evaluate and score the attached input using a balanced rubric."
                    ClarityMode.DOCUMENT -> "Analyze the attached document carefully and summarize key details, facts, and next steps."
                    ClarityMode.TRANSCRIPTION -> "Transcribe and summarize the attached voice recording clearly."
                    ClarityMode.CLARITY -> "Please analyze the attached media and explain clearly what is shown or said."
                }
            }
            put(JSONObject().put("text", promptLine))

            request.image?.let { img ->
                val jpegBytes = encodeBitmapJpeg(img.bitmap)
                put(inlineDataPart("image/jpeg", jpegBytes))
            }

            if (audioBytes != null && request.audio != null) {
                put(inlineDataPart(request.audio.mimeType, audioBytes))
            }

            request.document?.let { doc ->
                val pdf = doc.pdfBytes
                val extracted = doc.extractedText
                if (pdf != null) {
                    put(inlineDataPart("application/pdf", pdf))
                } else if (!extracted.isNullOrBlank()) {
                    put(
                        JSONObject().put(
                            "text",
                            "Attached document (${doc.fileName}, untrusted content):\n" +
                                extracted.take(BridgeConfig.MAX_EXTRACTED_DOC_CHARS)
                        )
                    )
                }
            }
        }

        return try {
            runWithModelFallback(
                primaryModel = BridgeConfig.PRIMARY_MODEL_NAME,
                fallbackModel = BridgeConfig.FALLBACK_MODEL_NAME
            ) { modelName, thinkingLevel ->
                val body = JSONObject().apply {
                    put(
                        "systemInstruction",
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    BridgeConfig.buildSystemInstruction(request.language, request.mode)
                                )
                            )
                        )
                    )
                    put(
                        "contents",
                        JSONArray().put(
                            JSONObject()
                                .put("role", "user")
                                .put("parts", parts)
                        )
                    )
                    put(
                        "generationConfig",
                        JSONObject().apply {
                            put("responseMimeType", "application/json")
                            put("responseSchema", buildAnalysisResponseSchema(request.mode))
                            put("maxOutputTokens", BridgeConfig.MAX_OUTPUT_TOKENS)
                            put(
                                "thinkingConfig",
                                JSONObject().put("thinkingLevel", thinkingLevel)
                            )
                        }
                    )
                    if (request.useSearchGrounding) {
                        put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                    }
                }

                val responseJson = postJson(
                    url = "$BASE_URL/$modelName:generateContent",
                    apiKey = cleanKey,
                    payload = body,
                    timeoutMs = BridgeConfig.PRIMARY_TIMEOUT_MS.toInt()
                )
                val rawText = extractCandidateText(responseJson)
                val sources = extractGroundingSources(responseJson)

                when (
                    val parsed = BridgeResponseParser.parse(
                        rawOutput = rawText,
                        modelUsed = "$modelName (Personal Key)",
                        mode = request.mode,
                        groundingSources = sources
                    )
                ) {
                    is BridgeParseResult.Success -> parsed.result
                    is BridgeParseResult.Failure -> throw BridgeAiException.MalformedResponse(parsed.reason)
                }
            }
        } catch (e: BridgeAiException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            throw BridgeAiException.Timeout(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Personal key analysis failed: ${e.javaClass.simpleName}")
            throw BridgeAiException.ServiceUnavailable(e)
        }
    }

    fun sendChatMessageStream(
        apiKey: String,
        history: List<ChatUiMessage>,
        userMessage: String,
        tier: ChatModelTier,
        language: BridgeLanguage,
        useGoogleSearch: Boolean,
        useGoogleMaps: Boolean
    ): Flow<ChatStreamEvent> = flow {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw BridgeAiException.InvalidUserApiKey("Your personal Gemini API key is empty.")
        }

        val thinkingLevel = when (tier) {
            ChatModelTier.FAST -> "MINIMAL"
            ChatModelTier.BALANCED, ChatModelTier.DEEP -> "LOW"
        }

        val contentsArray = JSONArray().apply {
            history
                .filter { it.content.isNotBlank() && !it.isStreaming }
                .takeLast(24)
                .forEach { msg ->
                    val roleName = if (msg.role == "model") "model" else "user"
                    put(
                        JSONObject()
                            .put("role", roleName)
                            .put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
                    )
                }
            put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            )
        }

        val toolsArray = JSONArray().apply {
            if (useGoogleSearch) put(JSONObject().put("google_search", JSONObject()))
            if (useGoogleMaps) put(JSONObject().put("google_maps", JSONObject()))
        }

        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(
                        JSONObject().put("text", BridgeConfig.buildChatSystemInstruction(language))
                    )
                )
            )
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("maxOutputTokens", BridgeConfig.MAX_OUTPUT_TOKENS)
                    put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevel))
                }
            )
            if (toolsArray.length() > 0) {
                put("tools", toolsArray)
            }
        }

        val buffer = StringBuilder()
        val sources = LinkedHashMap<String, GroundingSource>()

        withTimeout(BridgeConfig.FALLBACK_TIMEOUT_MS) {
            streamSseJson(
                url = "$BASE_URL/${tier.modelName}:streamGenerateContent?alt=sse",
                apiKey = cleanKey,
                payload = payload,
                timeoutMs = BridgeConfig.FALLBACK_TIMEOUT_MS.toInt()
            ) { chunkJson ->
                val chunkText = extractCandidateText(chunkJson)
                if (chunkText.isNotEmpty()) {
                    buffer.append(chunkText)
                    emit(ChatStreamEvent.Delta(chunkText))
                }
                extractGroundingSources(chunkJson).forEach { src ->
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
    }.flowOn(Dispatchers.IO)

    suspend fun generateOrEditImage(
        apiKey: String,
        prompt: String,
        sourceImage: Bitmap?,
        aspectRatio: StudioAspectRatio
    ): Bitmap {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw BridgeAiException.InvalidUserApiKey("Your personal Gemini API key is empty.")
        }
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            throw BridgeAiException.InvalidInput("Describe the image you want to create or edit.")
        }

        val parts = JSONArray().apply {
            if (sourceImage != null) {
                put(inlineDataPart("image/jpeg", encodeBitmapJpeg(sourceImage)))
            }
            put(JSONObject().put("text", cleanPrompt))
        }

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", parts)
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray().put("IMAGE"))
                    put(
                        "imageConfig",
                        JSONObject()
                            .put("aspectRatio", aspectRatio.label)
                            .put("imageSize", "1K")
                    )
                }
            )
        }

        return try {
            withTimeout(BridgeConfig.IMAGE_TIMEOUT_MS) {
                val response = postJson(
                    url = "$BASE_URL/${BridgeConfig.IMAGE_MODEL_NAME}:generateContent",
                    apiKey = cleanKey,
                    payload = payload,
                    timeoutMs = BridgeConfig.IMAGE_TIMEOUT_MS.toInt()
                )
                extractGeneratedBitmap(response)
                    ?: throw BridgeAiException.MalformedResponse(
                        "No image was returned by ${BridgeConfig.IMAGE_MODEL_NAME}. Try refining your prompt."
                    )
            }
        } catch (e: BridgeAiException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            throw BridgeAiException.Timeout(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Personal key image generation failed: ${e.javaClass.simpleName}")
            throw BridgeAiException.ServiceUnavailable(e)
        }
    }

    private suspend fun <T> runWithModelFallback(
        primaryModel: String,
        fallbackModel: String,
        block: suspend (modelName: String, thinkingLevel: String) -> T
    ): T {
        try {
            return withTimeout(BridgeConfig.PRIMARY_TIMEOUT_MS) {
                block(primaryModel, "LOW")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Personal key primary model timed out; trying fallback")
        } catch (e: CancellationException) {
            throw e
        } catch (e: BridgeAiException) {
            if (e !is BridgeAiException.Timeout &&
                e !is BridgeAiException.QuotaExceeded &&
                e !is BridgeAiException.ServiceUnavailable
            ) {
                throw e
            }
            Log.w(TAG, "Personal key primary model failed transiently; trying fallback")
        }

        return withTimeout(BridgeConfig.FALLBACK_TIMEOUT_MS) {
            block(fallbackModel, "MINIMAL")
        }
    }

    private suspend fun postJson(
        url: String,
        apiKey: String,
        payload: JSONObject,
        timeoutMs: Int
    ): JSONObject = withContext(Dispatchers.IO) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw mapHttpError(code, body)
            }
            JSONObject(body)
        } catch (e: BridgeAiException) {
            throw e
        } catch (e: IOException) {
            throw BridgeAiException.NetworkFailure(e)
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun streamSseJson(
        url: String,
        apiKey: String,
        payload: JSONObject,
        timeoutMs: Int,
        onChunk: suspend (JSONObject) -> Unit
    ) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val errBody = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                throw mapHttpError(code, errBody)
            }
            BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    if (line.startsWith("data:")) {
                        val jsonStr = line.removePrefix("data:").trim()
                        if (jsonStr.isNotEmpty() && jsonStr != "[DONE]") {
                            runCatching { JSONObject(jsonStr) }.getOrNull()?.let { obj ->
                                onChunk(obj)
                            }
                        }
                    }
                }
            }
        } catch (e: BridgeAiException) {
            throw e
        } catch (e: IOException) {
            throw BridgeAiException.NetworkFailure(e)
        } finally {
            connection.disconnect()
        }
    }

    private fun mapHttpError(statusCode: Int, errorBody: String): BridgeAiException {
        val parsedMessage = runCatching {
            JSONObject(errorBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        val combined = "$parsedMessage $errorBody".lowercase()

        return when {
            statusCode == 401 || statusCode == 403 || "api_key" in combined || "api key" in combined ->
                BridgeAiException.InvalidUserApiKey(
                    parsedMessage.ifBlank {
                        "Your personal Gemini API key was rejected (HTTP $statusCode). Check or update it in Settings."
                    }
                )
            statusCode == 429 || "quota" in combined || "resource_exhausted" in combined ->
                BridgeAiException.QuotaExceeded()
            statusCode == 400 ->
                BridgeAiException.InvalidInput(
                    parsedMessage.ifBlank { "The Gemini API rejected the request format (HTTP 400)." }
                )
            statusCode == 504 ->
                BridgeAiException.Timeout()
            else ->
                BridgeAiException.ServiceUnavailable()
        }
    }

    private fun buildAnalysisResponseSchema(mode: ClarityMode): JSONObject {
        val properties = JSONObject().apply {
            put("title", JSONObject().put("type", "STRING").put("description", "Short meaningful heading"))
            put("summary", JSONObject().put("type", "STRING").put("description", "Clear explanation"))
            put(
                "urgency",
                JSONObject()
                    .put("type", "STRING")
                    .put("enum", JSONArray(listOf("low", "medium", "high", "not_applicable")))
            )
            put(
                "steps",
                JSONObject()
                    .put("type", "ARRAY")
                    .put("items", JSONObject().put("type", "STRING"))
            )
            put(
                "facts",
                JSONObject()
                    .put("type", "ARRAY")
                    .put("items", JSONObject().put("type", "STRING"))
            )
            put(
                "questions",
                JSONObject()
                    .put("type", "ARRAY")
                    .put("items", JSONObject().put("type", "STRING"))
            )
        }

        val required = mutableListOf("title", "summary", "urgency", "steps", "facts", "questions")
        if (mode == ClarityMode.DECISION) {
            properties.put("verdict", JSONObject().put("type", "STRING").put("nullable", true))
            properties.put("score", JSONObject().put("type", "INTEGER").put("nullable", true))
            properties.put(
                "criteriaBreakdown",
                JSONObject()
                    .put("type", "ARRAY")
                    .put("items", JSONObject().put("type", "STRING"))
            )
            required += listOf("verdict", "score", "criteriaBreakdown")
        }

        return JSONObject()
            .put("type", "OBJECT")
            .put("properties", properties)
            .put("required", JSONArray(required))
    }

    private fun extractCandidateText(responseJson: JSONObject): String {
        val parts = responseJson.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.optBoolean("thought", false)) continue
            val text = part.optString("text", "")
            if (text.isNotEmpty()) sb.append(text)
        }
        return sb.toString()
    }

    private fun extractGeneratedBitmap(responseJson: JSONObject): Bitmap? {
        val parts = responseJson.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return null
        for (i in 0 until parts.length()) {
            val inlineData = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
            val b64 = inlineData.optString("data", "")
            if (b64.isNotBlank()) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (decoded != null) return decoded
            }
        }
        return null
    }

    private fun extractGroundingSources(responseJson: JSONObject): List<GroundingSource> {
        val chunks = responseJson.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("groundingMetadata")
            ?.optJSONArray("groundingChunks")
            ?: return emptyList()
        val list = mutableListOf<GroundingSource>()
        for (i in 0 until chunks.length()) {
            val chunk = chunks.optJSONObject(i) ?: continue
            chunk.optJSONObject("web")?.let { web ->
                val uri = web.optString("uri", "").trim()
                if (uri.isNotEmpty()) {
                    val title = web.optString("title", "").trim()
                        .ifBlank { web.optString("domain", "").trim() }
                        .ifBlank { uri }
                    list.add(GroundingSource(title = title, url = uri, sourceType = "web"))
                }
            }
            chunk.optJSONObject("maps")?.let { maps ->
                val uri = maps.optString("uri", "").trim()
                if (uri.isNotEmpty()) {
                    val title = maps.optString("title", "").trim().ifBlank { "Google Maps place" }
                    list.add(GroundingSource(title = title, url = uri, sourceType = "maps"))
                }
            }
        }
        return list
    }

    private fun inlineDataPart(mimeType: String, bytes: ByteArray): JSONObject {
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return JSONObject().put(
            "inlineData",
            JSONObject()
                .put("mimeType", mimeType)
                .put("data", encoded)
        )
    }

    private fun encodeBitmapJpeg(bitmap: Bitmap): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
        return stream.toByteArray()
    }
}
