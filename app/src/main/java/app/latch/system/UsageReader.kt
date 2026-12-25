package app.latch.system

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import app.latch.core.EventKind
import app.latch.core.UsageEvent

class UsageReader(context: Context, private val ignore: Set<String>) {
    private val stats = context.getSystemService(UsageStatsManager::class.java)

    fun read(from: Long, to: Long): List<UsageEvent> {
        val events = stats.queryEvents(from, to) ?: return emptyList()
        val out = mutableListOf<UsageEvent>()
        val e = UsageEvents.Event()
        while (events.getNextEvent(e)) {
            val kind = when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> EventKind.RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED -> EventKind.PAUSED
                UsageEvents.Event.ACTIVITY_STOPPED -> EventKind.STOPPED
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN,
                UsageEvents.Event.DEVICE_STARTUP -> EventKind.SCREEN_OFF
                else -> continue
            }
            if (kind != EventKind.SCREEN_OFF && e.packageName in ignore) continue
            out += UsageEvent(e.timeStamp, e.packageName.orEmpty(), e.className.orEmpty(), kind)
        }
        return out
    }
}
