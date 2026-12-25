package app.latch.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.latch.core.Phase
import app.latch.core.Session
import app.latch.core.nextChangeAt
import app.latch.core.phaseAt
import app.latch.latch

/** Rings when a focus round or break ends, even if the phone is asleep. */
class FocusAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (announceIfDone(context)) return
        val session = context.latch.repo.live.value.session ?: return
        when (phaseAt(session, System.currentTimeMillis())) {
            is Phase.Break -> Notices.focus(context, "Break time", "Five minutes. Your apps are open.")
            is Phase.Focus -> Notices.focus(context, "Back to focus", "Your apps are closed again.")
            Phase.Done -> Unit
        }
        sync(context)
    }

    companion object {
        /** Call whenever the session starts, pauses, resumes or ends. */
        fun sync(context: Context) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val pending = PendingIntent.getBroadcast(context, 0, Intent(context, FocusAlarm::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val at = context.latch.repo.live.value.session?.let { nextChangeAt(it, System.currentTimeMillis()) }
            when {
                at == null -> alarms.cancel(pending)
                android.os.Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms() ->
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        }

        fun announceIfDone(context: Context): Boolean {
            val done: Session = context.latch.repo.finishSessionIfDone() ?: return false
            val minutes = done.focusMinutes * if (done.pomodoro) done.rounds else 1
            Notices.focus(context, "Focus finished", "$minutes minutes, all yours.")
            return true
        }
    }
}
