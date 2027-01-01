package com.novaisland.launcher

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.TextUtils

/** Notification access is opt-in and is granted by the user in Android Settings. */
data class NovaNotification(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val postedAt: Long
)

class MochiNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        activeNotifications?.forEach { onNotificationPosted(it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val n = sbn.notification
        val extras = n.extras
        val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence("android.bigText")
            ?: extras.getCharSequence("android.text"))?.toString()?.trim().orEmpty()
        // Ignore notifications that contain no displayable text; the notification remains in Android's shade.
        if (title.isNotEmpty() || text.isNotEmpty()) {
            val appName = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
            } catch (_: Exception) { sbn.packageName }
            NotificationBridge.add(
                NovaNotification(sbn.key, sbn.packageName, appName,
                    title.ifEmpty { appName }, text, sbn.postTime),
                n.contentIntent
            )
            sendBroadcast(Intent(NotificationBridge.ACTION_UPDATED).setPackage(packageName))
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        NotificationBridge.remove(sbn.key)
        sendBroadcast(Intent(NotificationBridge.ACTION_UPDATED).setPackage(packageName))
    }
}

object NotificationBridge {
    const val ACTION_UPDATED = "com.novaisland.launcher.NOTIFICATION_UPDATED"
    private val lock = Any()
    private val history = ArrayList<NovaNotification>()
    private val intents = HashMap<String, PendingIntent?>()
    @Volatile var latestContentIntent: PendingIntent? = null
        private set

    val latest: NovaNotification? get() = synchronized(lock) { history.firstOrNull() }
    val items: List<NovaNotification> get() = synchronized(lock) { history.toList() }

    fun add(item: NovaNotification, contentIntent: PendingIntent?) = synchronized(lock) {
        history.removeAll { it.key == item.key }
        history.add(0, item)
        intents[item.key] = contentIntent
        while (history.size > 30) { val removed = history.removeAt(history.lastIndex); intents.remove(removed.key) }
        latestContentIntent = intents[history.firstOrNull()?.key]
    }

    fun remove(key: String) = synchronized(lock) {
        val wasLatest = history.firstOrNull()?.key == key
        history.removeAll { it.key == key }
        intents.remove(key)
        if (wasLatest) latestContentIntent = intents[history.firstOrNull()?.key]
    }

    fun clear() = synchronized(lock) { history.clear(); intents.clear(); latestContentIntent = null }
    fun contentIntent(key: String): PendingIntent? = synchronized(lock) { intents[key] }

    fun hasAccess(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        val expected = ComponentName(context, MochiNotificationListener::class.java)
        return !TextUtils.isEmpty(enabled) && enabled!!.split(":").any {
            ComponentName.unflattenFromString(it) == expected
        }
    }

    fun islandText(context: Context): String {
        if (!context.getSharedPreferences("nova_settings", Context.MODE_PRIVATE).getBoolean("island_enabled", true)) return ""
        if (!hasAccess(context)) return "●   Nova Island  ·  Enable notification access"
        val item = latest ?: return "●   Nova Island  ·  All quiet"
        val title = item.title.take(24).let { if (item.title.length > 24) it.dropLast(1) + "…" else it }
        val prefs = context.getSharedPreferences("nova_settings", Context.MODE_PRIVATE)
        val body = if (prefs.getBoolean("island_show_text", true)) item.text.replace('\n', ' ').take(34).let { if (item.text.length > 34) it.dropLast(1) + "…" else it } else ""
        return if (prefs.getBoolean("island_show_app", true)) {
            if (body.isBlank()) "●   ${item.appName}  ·  $title" else "●   ${item.appName}  ·  $title: $body"
        } else if (body.isBlank()) "●   $title" else "●   $title  ·  $body"
    }
}
