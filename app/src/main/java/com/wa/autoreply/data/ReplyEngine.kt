package com.wa.autoreply.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object ReplyEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun getRulesReply(message: String, rules: List<AutoReplyRule>): String? {
        for (rule in rules) {
            if (message.contains(rule.trigger, ignoreCase = true)) {
                return rule.reply
            }
        }
        return null
    }

    fun getAiReplySync(
        sender: String,
        message: String,
        apiKey: String,
        modelName: String,
        systemPrompt: String
    ): String {
        if (apiKey.isEmpty()) return "Error: Gemini API key is missing."
        try {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=$apiKey"
            val mediaType = "application/json; charset=utf-8".toMediaType()

            val requestJson = JSONObject().apply {
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONObject().apply {
                        put("text", systemPrompt)
                    })
                })
                put("contents", JSONObject().apply {
                    put("parts", JSONObject().apply {
                        put("text", "Sender Name: $sender\nMessage: $message")
                    })
                })
            }

            val body = requestJson.toString().toRequestBody(mediaType)
            val request = Request.Builder().url(url).post(body).build()

            val response = client.newCall(request).execute()
            val responseString = response.body?.string()

            if (response.isSuccessful && !responseString.isNullOrEmpty()) {
                val jsonResponse = JSONObject(responseString)
                val candidates = jsonResponse.optJSONArray("candidates")
                if (candidates != null && candidates.length() > 0) {
                    val candidate = candidates.getJSONObject(0)
                    val content = candidate.optJSONObject("content")
                    val parts = content?.optJSONArray("parts")
                    if (parts != null && parts.length() > 0) {
                        return parts.getJSONObject(0).optString("text")?.trim() ?: ""
                    }
                }
            }
            return "Error: response code ${response.code} or response was empty."
        } catch (e: Exception) {
            return "Error: ${e.message}"
        }
    }
}
