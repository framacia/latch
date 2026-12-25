package app.latch.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** One chat message. [raw] is what the model actually returned, so it can see its own earlier decisions. */
data class Turn(val fromUser: Boolean, val text: String, val raw: String? = null)

sealed interface Decision {
    data object Ask : Decision
    data class Pass(val minutes: Int) : Decision
    data object Hold : Decision
}

data class GateReply(val text: String, val decision: Decision, val raw: String? = null)

/** Everything the Gatekeeper is told. Usage totals are deliberately absent. */
data class CheckInContext(
    val app: String,
    val reason: Reason,
    val settings: GatekeeperSettings,
    val localTime: String,
    val passesToday: Int,
    val holdsToday: Int,
    /** The first thing they see, and the language they see it in. */
    val opening: String = OPENING_LINE,
    val language: String = "English",
)

enum class Trouble { NO_KEY, BAD_KEY, BILLING, BUSY, NO_CONNECTION, OTHER }

class GatekeeperException(val trouble: Trouble, cause: Throwable? = null) : Exception(trouble.name, cause)

interface Gatekeeper {
    /** Throws [GatekeeperException] when no answer can be had. */
    suspend fun decide(context: CheckInContext, turns: List<Turn>): GateReply
    suspend fun chat(settings: GatekeeperSettings, turns: List<Turn>): String
}

sealed interface Outcome {
    data object Talking : Outcome
    data class Offered(val minutes: Int) : Outcome
    data object Held : Outcome
    data class Unreachable(val trouble: Trouble) : Outcome
}

const val OPENING_LINE = "What do you need?"
const val HOLD_MS = 5 * 60_000L

/** What waiting out the timer earns when the Gatekeeper can't be reached. */
const val OFFLINE_WAIT_MS = 60_000L
const val OFFLINE_PASS_MINUTES = 5

fun longestPass(strictness: Int): Int = when (strictness) {
    1 -> 60
    2 -> 45
    3 -> 30
    4 -> 15
    else -> 10
}

/** One conversation at the door. */
class CheckIn(private val gatekeeper: Gatekeeper, private val context: CheckInContext) {
    data class State(
        val turns: List<Turn> = listOf(Turn(false, OPENING_LINE)),
        val thinking: Boolean = false,
        val outcome: Outcome = Outcome.Talking,
    )

    private val _state = MutableStateFlow(State(listOf(Turn(false, context.opening))))
    val state: StateFlow<State> = _state.asStateFlow()

    suspend fun send(text: String) {
        val s = _state.value
        if (text.isBlank() || s.thinking || s.outcome == Outcome.Held) return
        ask(s.turns + Turn(true, text.trim()))
    }

    suspend fun retry() {
        val s = _state.value
        if (s.outcome is Outcome.Unreachable && !s.thinking && s.turns.last().fromUser) ask(s.turns)
    }

    private suspend fun ask(turns: List<Turn>) {
        _state.value = State(turns, thinking = true)
        val next = try {
            val reply = gatekeeper.decide(context, turns)
            State(turns + Turn(false, reply.text, reply.raw), outcome = when (val d = reply.decision) {
                Decision.Ask -> Outcome.Talking
                Decision.Hold -> Outcome.Held
                is Decision.Pass -> Outcome.Offered(d.minutes.coerceIn(1, longestPass(context.settings.strictness)))
            })
        } catch (e: GatekeeperException) {
            State(turns, outcome = Outcome.Unreachable(e.trouble))
        }
        _state.update { next }
    }
}
