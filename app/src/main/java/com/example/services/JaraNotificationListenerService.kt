package com.example.services

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CapturedNotification(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val timestampMs: Long,
    val canReply: Boolean
)

/**
 * Opt-in Notification Listener for reading, summarizing, and voice quick-replying
 * to messaging notifications (WhatsApp/SMS/Telegram etc.).
 */
class JaraNotificationListenerService : NotificationListenerService() {

    private val replyActions = mutableMapOf<String, Pair<PendingIntent, RemoteInput>>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) instance = null
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn?.notification ?: return
        if (sbn.packageName == packageName) return
        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        var replyPair: Pair<PendingIntent, RemoteInput>? = null
        n.actions?.forEach { action ->
            val ri = action.remoteInputs?.firstOrNull()
            if (ri != null && action.actionIntent != null) {
                replyPair = action.actionIntent to ri
            }
        }
        if (replyPair != null) {
            replyActions[sbn.key] = replyPair!!
        }

        val item = CapturedNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            title = title,
            text = text,
            timestampMs = sbn.postTime,
            canReply = replyPair != null
        )
        _recentNotifications.value = (listOf(item) + _recentNotifications.value.filterNot { it.key == item.key })
            .take(20)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn?.key ?: return
        replyActions.remove(key)
    }

    fun sendQuickReply(notificationKey: String, replyText: String): Boolean {
        val (pendingIntent, remoteInput) = replyActions[notificationKey] ?: return false
        return try {
            val intent = Intent()
            val bundle = Bundle().apply {
                putCharSequence(remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
            pendingIntent.send(this, 0, intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        @Volatile
        var instance: JaraNotificationListenerService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _recentNotifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
        val recentNotifications: StateFlow<List<CapturedNotification>> = _recentNotifications.asStateFlow()
    }
}
