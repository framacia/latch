package app.latch.data

import app.latch.core.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

private const val KEEP_DAYS = 400L

/** The app's whole memory: your rules, what is in force now, and what has happened. */
class Repository(dir: File, private val clock: () -> Long = System::currentTimeMillis) {
    private val configStore = JsonStore(File(dir, "config.json"), AppConfig.serializer(), AppConfig())
    private val liveStore = JsonStore(File(dir, "live.json"), LiveState.serializer(), LiveState())
    private val historyStore = JsonStore(File(dir, "history.json"), History.serializer(), History())

    val config: StateFlow<AppConfig> = configStore.state
    val live: StateFlow<LiveState> = liveStore.state
    val history: StateFlow<History> = historyStore.state

    /** Milliseconds per app today. The guard keeps this current. */
    val usageToday = MutableStateFlow(history.value.usage[today().toString()].orEmpty())

    fun now(): ZonedDateTime = Instant.ofEpochMilli(clock()).atZone(ZoneId.systemDefault())
    fun today(): LocalDate = now().toLocalDate()

    // Rules

    fun saveLimit(limit: AppLimit) {
        configStore.update { c -> c.copy(limits = c.limits.replaceOrAdd(limit) { it.id == limit.id }) }
        startStreak()
    }

    fun deleteLimit(id: String) { configStore.update { c -> c.copy(limits = c.limits.filterNot { it.id == id }) } }

    fun saveHours(hours: BlockedHours) {
        configStore.update { c -> c.copy(hours = c.hours.replaceOrAdd(hours) { it.id == hours.id }) }
        startStreak()
    }

    fun deleteHours(id: String) { configStore.update { c -> c.copy(hours = c.hours.filterNot { it.id == id }) } }

    fun updateGatekeeper(change: (GatekeeperSettings) -> GatekeeperSettings) { configStore.update { it.copy(gatekeeper = change(it.gatekeeper)) } }
    fun updateFocus(change: (FocusSettings) -> FocusSettings) { configStore.update { it.copy(focus = change(it.focus)) } }
    fun finishSetup() { configStore.update { it.copy(setupDone = true) } }

    private fun startStreak() { historyStore.update { it.copy(since = it.since ?: today().toString()) } }

    // At the door

    fun logCheckIn(app: String) = log(LogKind.CHECK_IN, app)

    fun startPass(app: String, minutes: Int) {
        val now = clock()
        liveStore.update { s ->
            s.copy(passes = s.passes.filterValues { it.endsAt > now } + (app to Pass(now, now + minutes * 60_000L)), holds = s.holds - app)
        }
        log(LogKind.PASS, app, minutes)
    }

    fun endPass(app: String) { liveStore.update { it.copy(passes = it.passes - app) } }

    fun startHold(app: String) {
        val now = clock()
        liveStore.update { s -> s.copy(holds = s.holds.filterValues { it > now } + (app to now + HOLD_MS)) }
        log(LogKind.HOLD, app)
    }

    fun startEmergency(minutes: Int) {
        liveStore.update { it.copy(emergencyUntil = clock() + minutes * 60_000L) }
        log(LogKind.EMERGENCY, null, minutes)
    }

    fun endEmergency() { liveStore.update { it.copy(emergencyUntil = 0) } }

    fun verdictFor(app: String, neverBlock: Set<String> = emptySet()): Verdict =
        verdict(app, now(), config.value, live.value, usageToday.value, neverBlock)

    fun countToday(app: String, kind: LogKind): Int {
        val start = today().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return history.value.log.count { it.at >= start && it.kind == kind && it.app == app }
    }

    // Focus

    fun startSession() {
        val f = config.value.focus
        liveStore.update { it.copy(session = Session(f.apps, f.pomodoro, if (f.pomodoro) 25 else f.minutes, f.rounds, clock())) }
    }

    fun pauseSession() { liveStore.update { it.copy(session = it.session?.pause(clock())) } }
    fun resumeSession() { liveStore.update { it.copy(session = it.session?.resume(clock())) } }

    fun endSession() { takeSession { true } }

    /** Returns the session if it has just run out. Only one caller gets it. */
    fun finishSessionIfDone(): Session? = takeSession { phaseAt(it, clock()) == Phase.Done }

    @Synchronized
    private fun takeSession(ready: (Session) -> Boolean): Session? {
        val s = live.value.session?.takeIf(ready) ?: return null
        liveStore.update { it.copy(session = null) }
        val minutes = focusedMinutes(s, clock())
        if (minutes > 0) log(LogKind.SESSION, null, minutes)
        return s
    }

    // History

    fun recordUsage(days: Map<LocalDate, Map<String, Long>>) {
        val today = today()
        historyStore.update { h ->
            val merged = h.usage.toMutableMap()
            days.forEach { (date, apps) ->
                val all = merged[date.toString()].orEmpty().toMutableMap()
                // Android forgets old events, so a later read of a past day can only be less complete.
                apps.forEach { (app, ms) -> all.merge(app, ms, ::maxOf) }
                if (date < today) all.values.removeAll { it < 5_000 }
                merged[date.toString()] = all
            }
            val oldest = today.minusDays(KEEP_DAYS).toString()
            h.copy(usage = merged.filterKeys { it >= oldest }.toSortedMap())
        }
    }

    private fun log(kind: LogKind, app: String?, minutes: Int = 0) {
        val oldest = clock() - KEEP_DAYS * 24 * 3_600_000
        historyStore.update { h -> h.copy(log = h.log.filter { it.at >= oldest } + LogEntry(clock(), kind, app, minutes)) }
    }
}

private fun <T> List<T>.replaceOrAdd(item: T, same: (T) -> Boolean): List<T> =
    if (any(same)) map { if (same(it)) item else it } else this + item
