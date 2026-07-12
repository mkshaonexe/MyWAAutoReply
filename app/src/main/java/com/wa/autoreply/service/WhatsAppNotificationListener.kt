package com.wa.autoreply.service

import android.app.Notification
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.wa.autoreply.data.PreferencesManager
import com.wa.autoreply.data.ReplyEngine
import com.wa.autoreply.data.ReplyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttp
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class WhatsAppNotificationListener : NotificationListenerService() {

    private lateinit var prefsManager: PreferencesManager
    private val serviceScope = CoroutineScope(Dispatchers.IO)
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val TAG = "WANotificationListener"
        
        // Simple callback for UI updates
        var onLogAddedListener: (() -> Unit)? = null
    }

    override fun onCreate() {
        super.onCreate()
        prefsManager = PreferencesManager(this)
        Log.d(TAG, "Notification Listener Created")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)

        if (sbn == null) return

        // Verify if auto-reply is enabled globally
        if (!prefsManager.isEnabled) return

        val packageName = sbn.packageName
        // Intercept WhatsApp or WhatsApp Business notifications
        if (packageName != "com.whatsapp" && packageName != "com.whatsapp.w4b") return

        val notification = sbn.notification
        val extras = notification.extras ?: return

        // Get message info
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        // Skip empty notifications or group messages
        if (title.isEmpty() || text.isEmpty()) return

        // 1. Skip system notifications or media messages (like "Photo", "1 new message")
        if (text == "Photo" || text == "Video" || text == "Audio" || text.contains("new message")) return

        // 2. Check if group conversation.
        // extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION) is standard.
        // Also check if title contains "@" or is a group name (often WhatsApp titles contain ":" for groups, e.g. "User: Message")
        val isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false) ||
                (extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) != null)
        
        if (isGroup) {
            Log.d(TAG, "Skipping group message from: $title")
            return
        }

        // Verify that the notification has a reply action
        if (!NotificationReplyHelper.hasReplyAction(notification)) {
            Log.d(TAG, "Notification has no direct reply action")
            return
        }

        // Avoid double reply to same message: we check if the last log has the exact same message and sender
        val lastLogs = prefsManager.getLogs()
        if (lastLogs.isNotEmpty()) {
            val lastLog = lastLogs.first()
            if (lastLog.senderName == title && lastLog.incomingMessage == text && 
                System.currentTimeMillis() - lastLog.timestamp < 3000) {
                // Ignore if it's within 3 seconds (likely a duplicate trigger)
                Log.d(TAG, "Duplicate message ignored: $text")
                return
            }
        }

        Log.d(TAG, "New message intercepted from: $title -> $text")

        // Handle reply on background IO thread
        serviceScope.launch {
            if (prefsManager.isAiMode) {
                processAiReply(sbn, title, text)
            } else {
                processRulesReply(sbn, title, text)
            }
        }
    }

    private fun processRulesReply(sbn: StatusBarNotification, sender: String, message: String) {
        val rules = prefsManager.getRules()
        val replyContent = ReplyEngine.getRulesReply(message, rules)

        if (replyContent != null) {
            sendReplyAndLog(sbn, sender, message, replyContent, isAI = false)
        } else {
            Log.d(TAG, "No matching rule found for message: $message")
        }
    }

    private fun processAiReply(sbn: StatusBarNotification, sender: String, message: String) {
        val apiKey = prefsManager.geminiApiKey
        val modelName = prefsManager.geminiModel
        val systemPrompt = prefsManager.systemPrompt

        if (apiKey.isEmpty() || (apiKey.startsWith("AIzaSy") && apiKey.length < 20)) {
            Log.e(TAG, "Gemini API key is invalid or empty")
            return
        }

        val replyContent = ReplyEngine.getAiReplySync(sender, message, apiKey, modelName, systemPrompt)
        if (!replyContent.startsWith("Error:")) {
            sendReplyAndLog(sbn, sender, message, replyContent, isAI = true)
        } else {
            Log.e(TAG, "Gemini AI reply error: $replyContent")
        }
    }

    private fun sendReplyAndLog(
        sbn: StatusBarNotification,
        sender: String,
        message: String,
        replyText: String,
        isAI: Boolean
    ) {
        // Send actual reply through notification direct reply
        val success = NotificationReplyHelper.replyToNotification(this, sbn.notification, replyText)
        
        if (success) {
            Log.d(TAG, "Successfully replied to $sender with: $replyText")
            // Save the log
            val logItem = ReplyLog(
                senderName = sender,
                incomingMessage = message,
                outgoingReply = replyText,
                isAI = isAI
            )
            prefsManager.addLog(logItem)

            // Notify UI
            CoroutineScope(Dispatchers.Main).launch {
                onLogAddedListener?.invoke()
            }
        } else {
            Log.e(TAG, "Failed to send reply to $sender")
        }
    }
}
