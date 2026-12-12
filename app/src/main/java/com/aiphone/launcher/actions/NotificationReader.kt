package com.aiphone.launcher.actions

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.aiphone.launcher.brain.InboxMessage
import java.util.concurrent.ConcurrentLinkedDeque

/**
 * Keeps the last few chat-app notifications (WhatsApp, Telegram, Signal, Messenger) so the
 * assistant can read them out and reply to them. The person turns this on once in
 * Settings › Notification access.
 */
class NotificationReader : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val app = CHAT_APPS[sbn.packageName] ?: return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = n.extras
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
        val reply = n.actions?.firstOrNull { a -> a.remoteInputs?.isNotEmpty() == true }

        recent.addFirst(Entry(InboxMessage(sender, text, app, sbn.postTime), reply))
        while (recent.size > MAX) recent.removeLast()
    }

    private data class Entry(val message: InboxMessage, val replyAction: Notification.Action?)

    companion object {
        private const val MAX = 50
        private val recent = ConcurrentLinkedDeque<Entry>()

        private val CHAT_APPS = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "org.telegram.messenger" to "Telegram",
            "org.thoughtcrime.securesms" to "Signal",
            "com.facebook.orca" to "Messenger",
        )

        fun recent(): List<InboxMessage> = recent.map { it.message }

        /** Replies through the newest notification from this person. Returns false if none can be used. */
        fun reply(context: Context, name: String, text: String): Boolean {
            val entry = recent.firstOrNull {
                it.replyAction != null && it.message.sender.contains(name.trim(), ignoreCase = true)
            } ?: return false
            val action = entry.replyAction ?: return false
            val inputs = action.remoteInputs ?: return false
            val intent = Intent()
            val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
            RemoteInput.addResultsToIntent(inputs, intent, results)
            return try {
                action.actionIntent.send(context, 0, intent)
                true
            } catch (e: Exception) {
                false
            }
        }
    }
}
