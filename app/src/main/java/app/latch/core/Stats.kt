package app.latch.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private fun LogEntry.date(zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

/** Days in a row, today included, without going past a limit. */
fun streak(h: History, today: LocalDate, zone: ZoneId): Int {
    val since = h.since?.let(LocalDate::parse) ?: return 0
    val broken = h.log.filter { it.kind == LogKind.PASS || it.kind == LogKind.EMERGENCY }.mapTo(mutableSetOf()) { it.date(zone) }
    return generateSequence(today) { it.minusDays(1) }.takeWhile { it >= since && it !in broken }.count()
}

data class DayTotal(val date: LocalDate, val apps: Map<String, Long>) {
    val totalMs: Long get() = apps.values.sum()
}

data class Summary(val days: List<DayTotal>, val log: List<LogEntry>, val changePerDayMs: Long?) {
    val totalMs: Long get() = days.sumOf { it.totalMs }
    val averageMs: Long get() = days.averageMs() ?: 0
    val topApps: List<Pair<String, Long>>
        get() = days.flatMap { it.apps.entries }.groupBy({ it.key }, { it.value }).map { it.key to it.value.sum() }.sortedByDescending { it.second }

    fun count(kind: LogKind) = log.count { it.kind == kind }
}

/** Average over days that have data, so a phone that was off doesn't look like a good day. */
private fun List<DayTotal>.averageMs(): Long? = filter { it.totalMs > 0 }.takeIf { it.isNotEmpty() }?.let { d -> d.sumOf { it.totalMs } / d.size }

fun summarise(h: History, end: LocalDate, days: Int, zone: ZoneId): Summary {
    fun range(last: LocalDate) = (days - 1 downTo 0).map { last.minusDays(it.toLong()) }.map { DayTotal(it, h.usage[it.toString()].orEmpty()) }
    val current = range(end)
    val before = range(end.minusDays(days.toLong())).averageMs()
    val first = current.first().date
    return Summary(current, h.log.filter { it.date(zone) in first..end }, before?.let { (current.averageMs() ?: 0) - it })
}

/** Share of today's allowances used, from 0 to 1, or null when no limit applies today. */
fun allowanceUsed(config: AppConfig, usageMs: Map<String, Long>, weekday: Int): Float? {
    var used = 0L
    var allowed = 0L
    config.limits.filter { weekday in it.days }.forEach { l ->
        val cap = l.minutes * 60_000L
        val parts = if (l.shared) listOf(l.usedBy("", usageMs)) else l.apps.map { l.usedBy(it, usageMs) }
        used += parts.sumOf { it.coerceAtMost(cap) }
        allowed += cap * parts.size
    }
    return if (allowed == 0L) null else used.toFloat() / allowed
}

fun formatDuration(ms: Long): String {
    val m = ms / 60_000
    return when {
        m < 60 -> "${m}m"
        m % 60 == 0L -> "${m / 60}h"
        else -> "${m / 60}h ${m % 60}m"
    }
}

/** Countdown text. Rounds up, so it reads 0:01 until the moment it ends. */
fun formatClock(ms: Long): String {
    val s = (ms + 999) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
