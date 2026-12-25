package app.latch.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Puts the guard back on duty after a restart or an update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        GuardService.start(context)
        FocusAlarm.sync(context)
    }
}
