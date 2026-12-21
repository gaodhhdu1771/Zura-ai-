package com.example.services

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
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
 * to messaging notifications (WhatsApp/Messenger/SMS/Telegram etc.).
 * Automatically loads ALL currently active shade notifications on connect AND on refresh.
 */
class JaraNotificationListenerService : NotificationListenerService() {

    private val replyActions = mutableMapOf<String, Pair<PendingIntent, RemoteInput>>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
        refreshActiveNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) instance = null
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = parseNotification(sbn) ?: return
        _recentNotifications.value = (listOf(item) + _recentNotifications.value.filterNot { it.key == item.key })
            .sortedByDescending { it.timestampMs }
            .take(30)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn?.key ?: return
        replyActions.remove(key)
        _recentNotifications.value = _recentNotifications.value.filterNot { it.key == key }
    }

    fun refreshActiveNotifications(): List<CapturedNotification> {
        return try {
            val active = activeNotifications ?: return _recentNotifications.value
            val parsed = active
                .mapNotNull { parseNotification(it) }
                .sortedByDescending { it.timestampMs }
                .take(30)
            _recentNotifications.value = parsed
            parsed
        } catch (_: Exception) {
            _recentNotifications.value
        }
    }

    private fun parseNotification(sbn: StatusBarNotification?): CapturedNotification? {
        val n = sbn?.notification ?: return null
        if (sbn.packageName == packageName) return null
        val extras = n.extras ?: return null

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            .ifBlank { extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty() }
            .ifBlank { extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty() }

        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
            ?.takeLast(3)
            ?.joinToString(" • ")
            .orEmpty()

        val combinedText = when {
            bigText.isNotBlank() -> bigText
            normalText.isNotBlank() -> normalText
            textLines.isNotBlank() -> textLines
            else -> ""
        }

        if (title.isBlank() && combinedText.isBlank()) return null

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

        val appLabel = try {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            sbn.packageName.substringAfterLast('.')
        }

        return CapturedNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            title = title.ifBlank { appLabel },
            text = combinedText.ifBlank { "(নতুন নোটিফিকেশন)" },
            timestampMs = sbn.postTime,
            canReply = replyPair != null
        )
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

        fun isPermissionGranted(context: Context): Boolean {
            return try {
                NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
            } catch (_: Exception) {
                false
            }
        }

        fun ensureReboundIfEnabled(context: Context) {
            if (!isPermissionGranted(context)) return
            val existing = instance
            if (existing != null) {
                _isConnected.value = true
                existing.refreshActiveNotifications()
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    requestRebind(ComponentName(context, JaraNotificationListenerService::class.java))
                } catch (_: Exception) {
                }
            }
        }
    }
}
