package com.wa.autoreply.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class AutoReplyRule(
    val trigger: String,
    val reply: String
)

data class ReplyLog(
    val senderName: String,
    val incomingMessage: String,
    val outgoingReply: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isAI: Boolean
)

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("wa_auto_reply_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_MODE_AI = "mode_ai"
        private const val KEY_GEMINI_KEY = "gemini_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_SYSTEM_PROMPT = "system_prompt"
        private const val KEY_RULES = "rules"
        private const val KEY_LOGS = "logs"
    }

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var isAiMode: Boolean
        get() = prefs.getBoolean(KEY_MODE_AI, true) // default to AI mode
        set(value) = prefs.edit().putBoolean(KEY_MODE_AI, value).apply()

    var geminiApiKey: String
        get() = prefs.getString(KEY_GEMINI_KEY, "AIzaSyApmjiFsTRNZbE-FvFFnp4wtV6q3FF3q4A") ?: "AIzaSyApmjiFsTRNZbE-FvFFnp4wtV6q3FF3q4A"
        set(value) = prefs.edit().putString(KEY_GEMINI_KEY, value).apply()

    var geminiModel: String
        get() = prefs.getString(KEY_GEMINI_MODEL, "gemini-2.5-flash") ?: "gemini-2.5-flash"
        set(value) = prefs.edit().putString(KEY_GEMINI_MODEL, value).apply()

    var systemPrompt: String
        get() = prefs.getString(KEY_SYSTEM_PROMPT, "You are a polite, helpful AI assistant. Answer the user's message briefly and concisely, in under 20-30 words, and in a friendly human-like manner.") ?: "You are a polite, helpful AI assistant. Answer the user's message briefly and concisely, in under 20-30 words, and in a friendly human-like manner."
        set(value) = prefs.edit().putString(KEY_SYSTEM_PROMPT, value).apply()

    fun getRules(): List<AutoReplyRule> {
        val json = prefs.getString(KEY_RULES, null) ?: return listOf(
            AutoReplyRule("hello", "Hi! I am currently away. My AI assistant will help you."),
            AutoReplyRule("pricing", "Our standard pricing starts at $10/month! Let me know if you need more details.")
        )
        val type = object : TypeToken<List<AutoReplyRule>>() {}.type
        return try {
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveRules(rules: List<AutoReplyRule>) {
        val json = gson.toJson(rules)
        prefs.edit().putString(KEY_RULES, json).apply()
    }

    fun getLogs(): List<ReplyLog> {
        val json = prefs.getString(KEY_LOGS, null) ?: return emptyList()
        val type = object : TypeToken<List<ReplyLog>>() {}.type
        return try {
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addLog(log: ReplyLog) {
        val currentLogs = getLogs().toMutableList()
        currentLogs.add(0, log)
        if (currentLogs.size > 50) {
            currentLogs.removeAt(currentLogs.size - 1)
        }
        val json = gson.toJson(currentLogs)
        prefs.edit().putString(KEY_LOGS, json).apply()
    }

    fun clearLogs() {
        prefs.edit().remove(KEY_LOGS).apply()
    }
}
