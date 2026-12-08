package com.example.ai

import android.content.Context

data class CustomApiKeyConfig(
    val apiKey: String = "",
    val isEnabled: Boolean = false
) {
    val hasKey: Boolean get() = apiKey.isNotBlank()
    val isActive: Boolean get() = isEnabled && apiKey.isNotBlank()

    fun maskedPreview(): String {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) return "None"
        if (trimmed.length <= 8) return "\u2022\u2022\u2022\u2022\u2022\u2022\u2022\u2022"
        return "${trimmed.take(4)}\u2022\u2022\u2022\u2022${trimmed.takeLast(4)}"
    }
}

object ApiKeyValidator {
    fun validate(rawKey: String): String? {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            return "Paste your Gemini API key before saving."
        }
        if (trimmed.any { it.isWhitespace() }) {
            return "API keys cannot contain spaces or line breaks."
        }
        if (trimmed.length < 16) {
            return "That key looks too short to be a valid Gemini API key."
        }
        return null
    }
}

interface ApiKeyStore {
    fun load(userId: String): CustomApiKeyConfig
    fun save(userId: String, config: CustomApiKeyConfig)
    fun clear(userId: String)
}

class SharedPrefsApiKeyStore(context: Context) : ApiKeyStore {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    override fun load(userId: String): CustomApiKeyConfig {
        val safeUid = sanitizeUid(userId)
        val key = prefs.getString("$KEY_VALUE_PREFIX$safeUid", "").orEmpty()
        val enabled = prefs.getBoolean("$KEY_ENABLED_PREFIX$safeUid", false)
        return CustomApiKeyConfig(apiKey = key, isEnabled = enabled && key.isNotBlank())
    }

    override fun save(userId: String, config: CustomApiKeyConfig) {
        val safeUid = sanitizeUid(userId)
        val cleanKey = config.apiKey.trim()
        prefs.edit()
            .putString("$KEY_VALUE_PREFIX$safeUid", cleanKey)
            .putBoolean("$KEY_ENABLED_PREFIX$safeUid", config.isEnabled && cleanKey.isNotBlank())
            .apply()
    }

    override fun clear(userId: String) {
        val safeUid = sanitizeUid(userId)
        prefs.edit()
            .remove("$KEY_VALUE_PREFIX$safeUid")
            .remove("$KEY_ENABLED_PREFIX$safeUid")
            .apply()
    }

    private fun sanitizeUid(userId: String): String =
        userId.trim().ifBlank { "default" }

    companion object {
        private const val PREFS_NAME = "clearmind_user_api_keys"
        private const val KEY_VALUE_PREFIX = "gemini_api_key_"
        private const val KEY_ENABLED_PREFIX = "gemini_api_enabled_"
    }
}

class InMemoryApiKeyStore : ApiKeyStore {
    private val store = mutableMapOf<String, CustomApiKeyConfig>()

    override fun load(userId: String): CustomApiKeyConfig =
        store[userId] ?: CustomApiKeyConfig()

    override fun save(userId: String, config: CustomApiKeyConfig) {
        val clean = config.apiKey.trim()
        store[userId] = CustomApiKeyConfig(
            apiKey = clean,
            isEnabled = config.isEnabled && clean.isNotBlank()
        )
    }

    override fun clear(userId: String) {
        store.remove(userId)
    }
}
