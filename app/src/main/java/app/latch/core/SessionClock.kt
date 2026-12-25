package app.latch.core

const val BREAK_MINUTES = 5
private const val MIN = 60_000L

sealed interface Phase {
    data class Focus(val round: Int, val leftMs: Long) : Phase
    data class Break(val round: Int, val leftMs: Long) : Phase
    data object Done : Phase
}

private val Session.focusMs get() = focusMinutes * MIN
private val Session.roundMs get() = focusMs + BREAK_MINUTES * MIN
private val Session.totalRounds get() = if (pomodoro) rounds else 1
/** There is no break after the last round. */
private val Session.totalMs get() = totalRounds * roundMs - BREAK_MINUTES * MIN

private fun Session.elapsed(now: Long) = ((pausedAt ?: now) - startedAt - pausedMs).coerceAtLeast(0)

fun phaseAt(s: Session, now: Long): Phase {
    val t = s.elapsed(now)
    if (t >= s.totalMs) return Phase.Done
    val round = (t / s.roundMs).toInt() + 1
    val into = t % s.roundMs
    return if (into < s.focusMs) Phase.Focus(round, s.focusMs - into) else Phase.Break(round, s.roundMs - into)
}

/** When the current phase ends, or null while paused or done. */
fun nextChangeAt(s: Session, now: Long): Long? = if (s.pausedAt != null) null else when (val p = phaseAt(s, now)) {
    is Phase.Focus -> now + p.leftMs
    is Phase.Break -> now + p.leftMs
    Phase.Done -> null
}

fun endsAt(s: Session, now: Long): Long = now + (s.totalMs - s.elapsed(now)).coerceAtLeast(0)

fun Session.pause(now: Long): Session = if (pausedAt != null) this else copy(pausedAt = now)

fun Session.resume(now: Long): Session =
    pausedAt?.let { copy(pausedAt = null, pausedMs = pausedMs + (now - it)) } ?: this

fun focusedMinutes(s: Session, now: Long): Int {
    val t = s.elapsed(now).coerceAtMost(s.totalMs)
    val full = t / s.roundMs
    return ((full * s.focusMs + (t % s.roundMs).coerceAtMost(s.focusMs)) / MIN).toInt()
}
