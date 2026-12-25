package app.latch.core

/**
 * What the on-device model sorts a reason into. A model small enough for a phone is good at this
 * and bad at weighing things up, so [judge] does the weighing with fixed rules.
 */
enum class Kind { URGENT, TASK, FUN, UNCLEAR }

private const val USUAL_PASS = 10

/**
 * @param asked the minutes they mentioned, if any
 * @param replies how many times they have written in this conversation
 */
fun judge(kind: Kind, strictness: Int, passesToday: Int, asked: Int?, replies: Int): Decision {
    val longest = longestPass(strictness)
    fun pass(usual: Int) = Decision.Pass((asked ?: usual).coerceIn(1, longest))
    return when (kind) {
        Kind.URGENT -> pass(longest)
        // The stricter settings ration even good reasons.
        Kind.TASK -> when {
            strictness >= 5 && passesToday >= 1 -> Decision.Hold
            strictness == 4 && passesToday >= 3 -> Decision.Hold
            else -> pass(USUAL_PASS)
        }
        Kind.FUN -> when {
            strictness <= 1 -> pass(USUAL_PASS)
            strictness == 2 && passesToday == 0 -> Decision.Pass((asked ?: 5).coerceIn(1, 5))
            else -> Decision.Hold
        }
        Kind.UNCLEAR -> if (replies >= 3) Decision.Hold else Decision.Ask
    }
}

private val URGENT_WORDS = Regex(
    """\b(emergency|ambulance|hospital|heart attack|chest (pain|hurts)|on fire|a fire|car accident|car crash|bleeding|fainted|overdose|suicid\w*|""" +
        """emergencia|ambulancia|infarto|(duele|dolor (en|de)) (el |de )?pecho|incendio|accidente|sangrando|sangra|desmay\w*|sobredosis)""",
)

/** Too important to leave to a small model's reading. */
fun soundsUrgent(text: String): Boolean = URGENT_WORDS.containsMatchIn(text.lowercase())

private val NUMBER_WORDS = mapOf(
    "five" to 5, "ten" to 10, "fifteen" to 15, "twenty" to 20, "thirty" to 30,
    "cinco" to 5, "diez" to 10, "quince" to 15, "veinte" to 20, "treinta" to 30,
)
private val HALF_HOUR = Regex("""\b(media hora|half an hour|half hour)\b""")
private val ONE_HOUR = Regex("""\b(una hora|an hour|one hour)\b""")
private val HOURS = Regex("""\b(\d{1,2})\s*(h|hrs?|hours?|horas?)\b""")
private val MINUTES = Regex("""\b(\d{1,3}|${NUMBER_WORDS.keys.joinToString("|")})\s*(m|mins?|minutes?|minutos?|minutitos?)\b""")

/** The length of time someone asked for, in English or Spanish. */
fun minutesIn(text: String): Int? {
    val t = text.lowercase()
    MINUTES.find(t)?.let { m -> return m.groupValues[1].let { it.toIntOrNull() ?: NUMBER_WORDS.getValue(it) }.takeIf { it > 0 } }
    if (HALF_HOUR.containsMatchIn(t)) return 30
    if (ONE_HOUR.containsMatchIn(t)) return 60
    return HOURS.find(t)?.let { it.groupValues[1].toInt() * 60 }?.takeIf { it > 0 }
}
