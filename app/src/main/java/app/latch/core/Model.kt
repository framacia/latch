package app.latch.core

import kotlinx.serialization.Serializable

/** Weekdays are ISO numbers: Monday is 1, Sunday is 7. */
val EVERY_DAY: Set<Int> = (1..7).toSet()

@Serializable
data class AppLimit(
    val id: String,
    val apps: List<String>,
    val minutes: Int,
    /** True: the apps draw from one allowance. False: each app gets its own. */
    val shared: Boolean = false,
    val days: Set<Int> = EVERY_DAY,
)

@Serializable
data class BlockedHours(
    val id: String,
    val name: String,
    val apps: List<String>,
    val startMinute: Int,
    val endMinute: Int,
    /** The days on which the block starts. One that runs past midnight belongs to the day it began. */
    val days: Set<Int> = EVERY_DAY,
)

/** How the Gatekeeper sounds. [voice] is an instruction for the model; what you read on screen is translated. */
enum class Personality(val voice: String) {
    GENTLE("Warm and unhurried. Never guilt-trip."),
    BLUNT("Direct and plain. No cushioning, no insults."),
    PLAYFUL("Light, teasing, a little silly."),
    WITTY("Dry and clever, one good line at most."),
    ENCOURAGING("A coach who notices effort and progress."),
    REFLECTIVE("Calm. Ask what is underneath the urge."),
    SCEPTICAL("Politely unconvinced. Ask for specifics."),
    CONCISE("As few words as possible."),
}

/** Who does the thinking at a closed door. */
enum class Brain {
    /** Nobody: you wait a minute and get a short Pass. */
    NONE,
    /** A small model that runs on the phone. */
    PHONE,
    CLAUDE,
}

@Serializable
data class GatekeeperSettings(
    /** Blank means the default name in the phone's language. */
    val name: String = "",
    val personality: Personality = Personality.GENTLE,
    val strictness: Int = 3,
    val goals: String = "",
    val instructions: String = "",
    val model: String = DEFAULT_MODEL,
    val brain: Brain = Brain.NONE,
    /** Which on-device model to use. Blank means the one that suits this phone. */
    val phoneModel: String = "",
)

const val DEFAULT_MODEL = "claude-opus-5-6"

@Serializable
data class FocusSettings(
    val apps: List<String> = emptyList(),
    val pomodoro: Boolean = false,
    val minutes: Int = 25,
    val rounds: Int = 4,
)

@Serializable
data class AppConfig(
    val limits: List<AppLimit> = emptyList(),
    val hours: List<BlockedHours> = emptyList(),
    val gatekeeper: GatekeeperSettings = GatekeeperSettings(),
    val focus: FocusSettings = FocusSettings(),
    val setupDone: Boolean = false,
) {
    val guardedApps: Set<String>
        get() = (limits.flatMap { it.apps } + hours.flatMap { it.apps }).toSet()
}

@Serializable
data class Pass(val startedAt: Long, val endsAt: Long)

@Serializable
data class Session(
    val apps: List<String>,
    val pomodoro: Boolean,
    val focusMinutes: Int,
    val rounds: Int,
    val startedAt: Long,
    val pausedAt: Long? = null,
    val pausedMs: Long = 0,
)

/** What is in force right now. Times are epoch milliseconds. */
@Serializable
data class LiveState(
    val passes: Map<String, Pass> = emptyMap(),
    val holds: Map<String, Long> = emptyMap(),
    val emergencyUntil: Long = 0,
    val session: Session? = null,
)

enum class LogKind { CHECK_IN, PASS, HOLD, EMERGENCY, SESSION }

@Serializable
data class LogEntry(val at: Long, val kind: LogKind, val app: String? = null, val minutes: Int = 0)

@Serializable
data class History(
    /** ISO date to package to milliseconds in the foreground. */
    val usage: Map<String, Map<String, Long>> = emptyMap(),
    val log: List<LogEntry> = emptyList(),
    /** ISO date of the first limit or blocked hours. Streaks start here. */
    val since: String? = null,
)
