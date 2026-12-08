package com.example.ai

import com.example.config.ClarityMode
import com.example.model.BridgeResult
import com.example.model.GroundingSource
import com.example.model.UrgencyLevel
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

sealed class BridgeParseResult {
    data class Success(val result: BridgeResult) : BridgeParseResult()
    data class Failure(val reason: String, val isHtmlErrorPage: Boolean = false) : BridgeParseResult()
}

object BridgeResponseParser {

    fun looksLikeHtml(raw: String): Boolean {
        val trimmed = raw.trimStart().lowercase()
        return trimmed.startsWith("<!doctype") ||
            trimmed.startsWith("<html") ||
            trimmed.startsWith("<head") ||
            trimmed.startsWith("<body") ||
            (trimmed.startsWith("<") && trimmed.contains("</html>"))
    }

    fun parse(
        rawOutput: String,
        modelUsed: String? = null,
        mode: ClarityMode = ClarityMode.CLARITY,
        groundingSources: List<GroundingSource> = emptyList()
    ): BridgeParseResult {
        val trimmed = stripMarkdownFence(rawOutput.trim())
        if (trimmed.isEmpty()) {
            return BridgeParseResult.Failure("The AI service returned an empty response.")
        }

        if (looksLikeHtml(trimmed)) {
            return BridgeParseResult.Failure(
                reason = "The AI service returned an unexpected HTML error page instead of structured data.",
                isHtmlErrorPage = true
            )
        }

        return try {
            val json = JSONObject(trimmed)
            val title = json.optString("title", "").trim()
            val summary = json.optString("summary", "").trim()
            if (title.isEmpty() || summary.isEmpty()) {
                return BridgeParseResult.Failure(
                    "The response was incomplete and did not include a clear title and explanation."
                )
            }

            val urgency = UrgencyLevel.fromWire(json.optString("urgency", "not_applicable"))
            val steps = readStringList(json.optJSONArray("steps"))
            val facts = readStringList(json.optJSONArray("facts"))
            val questions = readStringList(json.optJSONArray("questions"))
            val verdict = json.optString("verdict", "").trim().takeIf {
                it.isNotEmpty() && !it.equals("null", ignoreCase = true)
            }
            val score = if (json.has("score") && !json.isNull("score")) {
                json.optInt("score", -1).takeIf { it in 0..100 }
            } else {
                null
            }
            val criteriaBreakdown = readStringList(json.optJSONArray("criteriaBreakdown"))

            BridgeParseResult.Success(
                BridgeResult(
                    title = title,
                    summary = summary,
                    urgency = urgency,
                    steps = steps,
                    facts = facts,
                    questions = questions,
                    isSampleDemo = false,
                    modelUsed = modelUsed,
                    mode = mode,
                    verdict = verdict,
                    score = score,
                    criteriaBreakdown = criteriaBreakdown,
                    groundingSources = groundingSources
                )
            )
        } catch (_: JSONException) {
            BridgeParseResult.Failure(
                "The AI response was not valid structured JSON and could not be displayed reliably."
            )
        }
    }

    private fun stripMarkdownFence(raw: String): String {
        if (!raw.startsWith("```")) return raw
        val firstNewline = raw.indexOf('\n')
        val closingFence = raw.lastIndexOf("```")
        return if (firstNewline != -1 && closingFence > firstNewline) {
            raw.substring(firstNewline + 1, closingFence).trim()
        } else {
            raw
        }
    }

    private fun readStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optString(index, "").trim()
                if (item.isNotEmpty() && item != "null") {
                    add(item)
                }
            }
        }
    }
}
