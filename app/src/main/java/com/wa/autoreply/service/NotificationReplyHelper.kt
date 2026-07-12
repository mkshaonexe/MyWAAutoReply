package com.wa.autoreply.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle

object NotificationReplyHelper {

    fun replyToNotification(context: Context, notification: Notification, replyText: String): Boolean {
        val actions = notification.actions ?: return false

        for (action in actions) {
            val remoteInputs = action.remoteInputs ?: continue
            for (remoteInput in remoteInputs) {
                // Look for an action that has RemoteInput
                if (remoteInput.resultKey != null) {
                    try {
                        val replyBundle = Bundle()
                        replyBundle.putCharSequence(remoteInput.resultKey, replyText)

                        val intent = Intent()
                        RemoteInput.addResultsToIntent(
                            arrayOf(remoteInput),
                            intent,
                            replyBundle
                        )

                        // Set the reply source to FREE_FORM (similar to typing on keyboard)
                        RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)

                        action.actionIntent.send(context, 0, intent)
                        return true
                    } catch (e: PendingIntent.CanceledException) {
                        e.printStackTrace()
                    }
                }
            }
        }
        return false
    }

    /**
     * Helper to check if a notification has a direct reply action.
     */
    fun hasReplyAction(notification: Notification): Boolean {
        val actions = notification.actions ?: return false
        for (action in actions) {
            val remoteInputs = action.remoteInputs ?: continue
            for (remoteInput in remoteInputs) {
                if (remoteInput.resultKey != null) {
                    return true
                }
            }
        }
        return false
    }
}
