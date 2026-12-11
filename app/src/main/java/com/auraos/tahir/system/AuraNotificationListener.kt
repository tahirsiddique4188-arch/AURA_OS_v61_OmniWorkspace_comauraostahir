package com.auraos.tahir.system

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

data class CapturedNotification(
    val packageName: String,
    val title: String,
    val text: String,
    val timestamp: Long,
    val replyPendingIntent: PendingIntent? = null,
    val remoteInput: RemoteInput? = null
)

class AuraNotificationListener : NotificationListenerService() {

    companion object {
        @Volatile
        var isConnected: Boolean = false
            private set

        @Volatile
        var onNewNotificationCallback: ((CapturedNotification) -> Unit)? = null

        private val recentNotifications = CopyOnWriteArrayList<CapturedNotification>()

        fun getRecent(limit: Int = 15): List<CapturedNotification> {
            return recentNotifications.takeLast(limit).reversed()
        }

        fun replyToLatestNotification(
            context: Context,
            query: String,
            replyMessage: String
        ): Pair<Boolean, String> {
            val q = query.trim().lowercase()
            val target = getRecent(25).firstOrNull { n ->
                n.replyPendingIntent != null && n.remoteInput != null && (
                    q.isEmpty() ||
                        n.title.lowercase().contains(q) ||
                        n.packageName.lowercase().contains(q) ||
                        n.text.lowercase().contains(q)
                    )
            } ?: return false to "No replyable notification found matching '$query'."

            val pi = target.replyPendingIntent ?: return false to "Notification has no reply action."
            val ri = target.remoteInput ?: return false to "Notification has no remote input."

            return try {
                val fillIntent = Intent()
                val bundle = Bundle().apply {
                    putCharSequence(ri.resultKey, replyMessage)
                }
                RemoteInput.addResultsToIntent(arrayOf(ri), fillIntent, bundle)
                pi.send(context, 0, fillIntent)
                true to "Replied directly to ${target.title} (${target.packageName}): $replyMessage"
            } catch (e: Exception) {
                false to "Direct notification reply failed: ${e.message}"
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        try {
            activeNotifications?.forEach { record(it) }
        } catch (_: Exception) {
        }
    }

    override fun onListenerDisconnected() {
        isConnected = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) record(sbn)
    }

    private fun record(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        var replyPi: PendingIntent? = null
        var replyRi: RemoteInput? = null
        notification.actions?.forEach { action ->
            val ri = action.remoteInputs?.firstOrNull()
            if (ri != null && action.actionIntent != null && replyPi == null) {
                replyPi = action.actionIntent
                replyRi = ri
            }
        }

        val captured = CapturedNotification(
                packageName = sbn.packageName.orEmpty(),
                title = title,
                text = text,
                timestamp = sbn.postTime,
                replyPendingIntent = replyPi,
                remoteInput = replyRi
            )
        recentNotifications.add(captured)
        runCatching { onNewNotificationCallback?.invoke(captured) }
        while (recentNotifications.size > 40) {
            recentNotifications.removeAt(0)
        }
    }
}
