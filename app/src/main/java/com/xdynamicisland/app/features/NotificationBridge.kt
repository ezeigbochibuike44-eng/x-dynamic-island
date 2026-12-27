package com.xdynamicisland.app.features

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.xdynamicisland.app.overlay.IslandService

/** Shows notifications and calls in the island. Nothing here is stored or sent anywhere. */
class NotificationBridge : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val island = IslandService.instance ?: return
        if (sbn.packageName == packageName || !Prefs(this).notifications) return
        val n = sbn.notification
        val isCall = n.category == Notification.CATEGORY_CALL
        if (!isCall && (sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0)) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val body = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val actions = n.actions.orEmpty().take(2).map { action ->
            action.title.toString() to { send(action.actionIntent) }
        }
        val open = n.contentIntent?.let { intent -> listOf("Open" to { send(intent) }) }.orEmpty()
        island.showMessage(title, body, if (isCall) actions else open, if (isCall) 30000L else 5000L, if (isCall) 0xFF40E0A0.toInt() else 0xFF6FA8DC.toInt())
    }

    private fun send(intent: android.app.PendingIntent) {
        try {
            intent.send()
        } catch (e: android.app.PendingIntent.CanceledException) {
            // The notification is gone; nothing to do.
        }
    }

    companion object {
        /** Current track, or null without notification access or when nothing is playing. */
        fun nowPlaying(context: Context): String? = try {
            val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val component = ComponentName(context, NotificationBridge::class.java)
            manager.getActiveSessions(component).firstOrNull()?.metadata
                ?.getString(MediaMetadata.METADATA_KEY_TITLE)
        } catch (e: SecurityException) {
            null
        }
    }
}
