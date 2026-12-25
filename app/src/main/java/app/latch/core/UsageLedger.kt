package app.latch.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class EventKind { RESUMED, PAUSED, STOPPED, SCREEN_OFF }

data class UsageEvent(val time: Long, val pkg: String, val cls: String, val kind: EventKind)

/** Turns Android's stream of "screen opened / closed" events into time per app per day. */
class UsageLedger(private val zone: ZoneId) {
    private class Open(var since: Long) {
        val resumed = mutableSetOf<String>()
    }

    private val open = mutableMapOf<String, Open>()
    private val awaitingStop = mutableMapOf<Pair<String, String>, Int>()
    private val closed = mutableMapOf<LocalDate, MutableMap<String, Long>>()

    fun accept(e: UsageEvent) {
        val screen = e.pkg to e.cls
        when (e.kind) {
            EventKind.RESUMED -> open.getOrPut(e.pkg) { Open(e.time) }.resumed += e.cls
            EventKind.PAUSED -> {
                awaitingStop.merge(screen, 1, Int::plus)
                close(e)
            }
            // The stop that follows a pause is old news: a newer screen of the same class may be open by now.
            // A stop with no pause before it means the app died.
            EventKind.STOPPED -> {
                val pending = awaitingStop[screen] ?: 0
                if (pending > 0) awaitingStop[screen] = pending - 1 else close(e)
            }
            EventKind.SCREEN_OFF -> {
                open.forEach { (pkg, o) -> add(pkg, o.since, e.time, closed) }
                open.clear()
                awaitingStop.clear()
            }
        }
    }

    private fun close(e: UsageEvent) {
        val o = open[e.pkg] ?: return
        if (!o.resumed.remove(e.cls) || o.resumed.isNotEmpty()) return
        open.remove(e.pkg)
        add(e.pkg, o.since, e.time, closed)
    }

    fun foreground(): Set<String> = open.keys.toSet()

    fun usageOn(date: LocalDate, now: Long): Map<String, Long> = days(now)[date].orEmpty()

    /** Every day seen so far, with apps that are still open counted up to [now]. */
    fun days(now: Long): Map<LocalDate, Map<String, Long>> {
        val all = closed.mapValuesTo(mutableMapOf()) { it.value.toMutableMap() }
        open.forEach { (pkg, o) -> add(pkg, o.since, now, all) }
        return all
    }

    /** Drops days before [date]; they have been saved elsewhere. */
    fun forgetBefore(date: LocalDate) {
        closed.keys.removeAll { it < date }
    }

    private fun add(pkg: String, from: Long, to: Long, into: MutableMap<LocalDate, MutableMap<String, Long>>) {
        var start = from
        while (start < to) {
            val date = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            val end = minOf(to, date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
            into.getOrPut(date) { mutableMapOf() }.merge(pkg, end - start, Long::plus)
            start = end
        }
    }
}

/** Events can surface slightly late, so reads overlap and repeats are dropped here. */
class EventWindow(start: Long = 0) {
    private val seen = LinkedHashSet<UsageEvent>()
    private var latest = start

    val readFrom: Long get() = (latest - OVERLAP_MS).coerceAtLeast(0)

    fun fresh(events: List<UsageEvent>): List<UsageEvent> {
        val new = events.filter(seen::add)
        latest = maxOf(latest, new.maxOfOrNull { it.time } ?: 0)
        seen.removeAll { it.time < readFrom }
        return new
    }

    companion object {
        const val OVERLAP_MS = 3_000L
    }
}
