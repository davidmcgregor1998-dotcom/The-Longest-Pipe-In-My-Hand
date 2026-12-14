package com.longestpipe.tlp.broadcast

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.longestpipe.tlp.MainActivity

/** Fires once when a broadcast session's time is up. Tapping it goes home. */
class BroadcastEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val label = BroadcastSession.appLabel(context) ?: "Broadcast"
        BroadcastSession.finish(context, SessionLog.Ended.TIME_UP)
        BroadcastSession.ensureChannel(context)
        val home = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .putExtra(MainActivity.EXTRA_JUNCTION, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(context, BroadcastSession.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("$label · time's up")
            .setContentText("Your broadcast session has ended. Tap to return to the pipe.")
            .setContentIntent(home)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java).notify(BroadcastSession.NOTIFICATION_ID, n)
        } catch (_: SecurityException) {
            // Notifications declined: the session still ended; nothing else to do.
        }
    }
}
