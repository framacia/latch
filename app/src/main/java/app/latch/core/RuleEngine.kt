package app.latch.core

import java.time.DayOfWeek
import java.time.ZonedDateTime

/** Why an app is blocked. */
sealed interface Reason {
    data class LimitReached(val limitId: String, val minutes: Int, val shared: Boolean) : Reason
    data class Hours(val id: String, val name: String, val endsAt: Long) : Reason
    data class Focus(val phaseEndsAt: Long?) : Reason
}

sealed interface Verdict {
    data object Allowed : Verdict
    data class Blocked(val reason: Reason, val holdUntil: Long?) : Verdict
}

/** Decides whether [pkg] may be open at [now]. Emergency Pass, then Pass, then the rules. */
fun verdict(
    pkg: String,
    now: ZonedDateTime,
    config: AppConfig,
    live: LiveState,
    usageMs: Map<String, Long>,
    neverBlock: Set<String> = emptySet(),
): Verdict {
    val ms = now.toInstant().toEpochMilli()
    if (pkg in neverBlock || ms < live.emergencyUntil) return Verdict.Allowed
    val pass = live.passes[pkg]
    if (pass != null && ms < pass.endsAt) return Verdict.Allowed
    val reason = reasonFor(pkg, now, config, live, usageMs) ?: return Verdict.Allowed
    return Verdict.Blocked(reason, live.holds[pkg]?.takeIf { ms < it })
}

/** The rule that blocks [pkg], leaving passes aside. */
fun reasonFor(pkg: String, now: ZonedDateTime, config: AppConfig, live: LiveState, usageMs: Map<String, Long>): Reason? {
    val ms = now.toInstant().toEpochMilli()
    live.session?.takeIf { pkg in it.apps }?.let { session ->
        if (phaseAt(session, ms) is Phase.Focus) return Reason.Focus(nextChangeAt(session, ms))
    }
    config.hours.forEach { h ->
        if (pkg in h.apps) h.activeUntil(now)?.let { return Reason.Hours(h.id, h.name, it) }
    }
    config.limits.forEach { l ->
        if (pkg in l.apps && now.dayOfWeek.value in l.days && l.usedBy(pkg, usageMs) >= l.minutes * 60_000L)
            return Reason.LimitReached(l.id, l.minutes, l.shared)
    }
    return null
}

/** Time that counts against this limit for [pkg]. */
fun AppLimit.usedBy(pkg: String, usageMs: Map<String, Long>): Long =
    if (shared) apps.sumOf { usageMs[it] ?: 0 } else usageMs[pkg] ?: 0

/** When the block in force at [now] ends, or null if none is. */
fun BlockedHours.activeUntil(now: ZonedDateTime): Long? {
    val overnight = endMinute <= startMinute
    // A block that began yesterday can still be running.
    for (back in 0L..(if (overnight) 1L else 0L)) {
        val day = now.toLocalDate().minusDays(back)
        if (day.dayOfWeek.value !in days) continue
        val start = day.atMinute(startMinute, now)
        val end = day.plusDays(if (overnight) 1 else 0).atMinute(endMinute, now)
        if (!now.isBefore(start) && now.isBefore(end)) return end.toInstant().toEpochMilli()
    }
    return null
}

private fun java.time.LocalDate.atMinute(minute: Int, like: ZonedDateTime) =
    atTime(minute / 60, minute % 60).atZone(like.zone)

/** A limit that is blocking something today can't be edited, or editing would beat the Gatekeeper. */
fun isLocked(limit: AppLimit, now: ZonedDateTime, usageMs: Map<String, Long>): Boolean =
    now.dayOfWeek.value in limit.days && limit.apps.any { limit.usedBy(it, usageMs) >= limit.minutes * 60_000L }

fun isLocked(hours: BlockedHours, now: ZonedDateTime): Boolean = hours.activeUntil(now) != null

fun Set<Int>.describeDays(): String = when (this) {
    EVERY_DAY -> "Every day"
    setOf(1, 2, 3, 4, 5) -> "Weekdays"
    setOf(6, 7) -> "Weekends"
    else -> sorted().joinToString(", ") { DayOfWeek.of(it).name.take(3).lowercase().replaceFirstChar(Char::uppercase) }
}
