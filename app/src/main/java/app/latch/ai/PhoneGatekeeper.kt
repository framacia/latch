package app.latch.ai

import app.latch.core.*

enum class LineKind { URGENT, PASS, HOLD, SPENT, ASK }

/** Picks something to say. The lines are written ahead of time; see res/values/lines.xml. */
fun interface Lines {
    fun pick(personality: Personality, kind: LineKind): String
}

/** The free Gatekeeper: a small model sorts the reason, fixed rules decide, and the words are ready-made. */
class PhoneGatekeeper(private val sorter: Sorter, private val lines: Lines) : Gatekeeper {
    override suspend fun decide(context: CheckInContext, turns: List<Turn>): GateReply {
        val said = turns.filter { it.fromUser }.map { it.text }
        // "Open it" followed by "to answer my sister" only makes sense together.
        val reason = said.takeLast(3).joinToString(". ")
        val kind = if (soundsUrgent(reason)) Kind.URGENT else sorter.sort(reason)
        val asked = said.asReversed().firstNotNullOfOrNull(::minutesIn)
        val decision = judge(kind, context.settings.strictness, context.passesToday, asked, said.size)
        val line = when {
            kind == Kind.URGENT -> LineKind.URGENT
            decision is Decision.Pass -> LineKind.PASS
            decision == Decision.Hold -> if (kind == Kind.TASK) LineKind.SPENT else LineKind.HOLD
            else -> LineKind.ASK
        }
        return GateReply(lines.pick(context.settings.personality, line), decision)
    }
}
