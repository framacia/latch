package app.latch.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.latch.MainActivity
import app.latch.R

object Notices {
    const val GUARD_ID = 1
    private const val FOCUS_ID = 2
    private const val GUARD = "guard"
    private const val FOCUS = "focus"

    fun createChannels(context: Context) {
        val m = context.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel(GUARD, context.getString(R.string.n_guard), NotificationManager.IMPORTANCE_LOW).apply {
            description = context.getString(R.string.n_guard_about)
            setShowBadge(false)
        })
        m.createNotificationChannel(NotificationChannel(FOCUS, context.getString(R.string.n_focus), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.n_focus_about)
        })
    }

    fun guard(context: Context, text: String): Notification = base(context, GUARD)
        .setContentTitle(context.getString(R.string.n_guard))
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .build()

    fun focus(context: Context, title: String, text: String) {
        val n = base(context, FOCUS).setContentTitle(title).setContentText(text).setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM).setDefaults(NotificationCompat.DEFAULT_ALL).build()
        context.getSystemService(NotificationManager::class.java).notify(FOCUS_ID, n)
    }

    fun update(context: Context, text: String) =
        context.getSystemService(NotificationManager::class.java).notify(GUARD_ID, guard(context, text))

    private fun base(context: Context, channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_bolt)
        .setColor(0xFFD9A94A.toInt())
        .setContentIntent(
            PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )
}
