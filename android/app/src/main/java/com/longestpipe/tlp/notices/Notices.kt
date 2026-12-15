package com.longestpipe.tlp.notices

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject

/** One app's waiting notifications, as the home sees them: never the content, just who and how many. */
data class NoticeGroup(val packageName: String, val label: String, val count: Int, val newestMs: Long)

/** Pure rules, unit-tested: what counts as a notification worth a bubble. */
object NoticeRules {
    data class Entry(val packageName: String, val ongoing: Boolean, val groupSummary: Boolean, val postedMs: Long)

    fun groups(entries: List<Entry>, ownPackage: String, label: (String) -> String): List<NoticeGroup> =
        entries.asSequence()
            .filter { !it.ongoing && !it.groupSummary && it.packageName != ownPackage }
            .groupBy { it.packageName }
            .map { (pkg, list) -> NoticeGroup(pkg, label(pkg), list.size, list.maxOf { it.postedMs }) }
            .sortedByDescending { it.newestMs }

    /** The page receives labels and counts only (max 12 apps), no package names or content. */
    fun pageJson(groups: List<NoticeGroup>): String {
        val arr = JSONArray()
        groups.take(12).forEach { g -> arr.put(JSONObject().put("app", g.label.take(40)).put("count", g.count.coerceAtMost(99))) }
        return arr.toString()
    }
}

/**
 * Notification access is optional and only exists if David switches it on in Android settings.
 * The service keeps nothing: it answers "what is waiting right now" and tells the home when it changes.
 */
class NoticeListener : NotificationListenerService() {
    override fun onListenerConnected() { instance = this; changed() }
    override fun onListenerDisconnected() { if (instance === this) instance = null; changed() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = changed()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = changed()
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }

    companion object {
        @Volatile var instance: NoticeListener? = null
            private set
        private val main = Handler(Looper.getMainLooper())
        /** Set by MainActivity while the home is in front. */
        @Volatile var onChange: (() -> Unit)? = null
        /** Set by NoticesActivity while it is open. */
        @Volatile var onChangeHere: (() -> Unit)? = null
        private val notify = Runnable { onChange?.invoke(); onChangeHere?.invoke() }
        private fun changed() { main.removeCallbacks(notify); main.postDelayed(notify, 150) }

        fun cancel(key: String) { try { instance?.cancelNotification(key) } catch (_: Exception) { } }

        fun allowed(c: Context): Boolean {
            val flat = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(c, NoticeListener::class.java)
            return flat.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        fun active(): List<StatusBarNotification> = try { instance?.activeNotifications?.toList() ?: emptyList() } catch (_: Exception) { emptyList() }

        fun groups(c: Context): List<NoticeGroup> {
            val pm = c.packageManager
            val entries = active().map {
                NoticeRules.Entry(
                    it.packageName,
                    ongoing = it.isOngoing || (it.notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0,
                    groupSummary = (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
                    postedMs = it.postTime,
                )
            }
            return NoticeRules.groups(entries, c.packageName) { pkg -> label(pm, pkg) }
        }

        fun label(pm: PackageManager, pkg: String): String = try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) { pkg.substringAfterLast('.') }
    }
}
