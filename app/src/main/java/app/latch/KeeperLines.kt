package app.latch

import androidx.annotation.ArrayRes
import app.latch.ai.LineKind
import app.latch.core.Personality

/** The ready-made lines for a decision, in this voice. */
@ArrayRes
fun linesFor(p: Personality, kind: LineKind): Int = when (kind) {
    LineKind.URGENT -> R.array.lines_any_urgent
    LineKind.SPENT -> R.array.lines_any_spent
    else -> {
        val (pass, hold, ask) = when (p) {
            Personality.GENTLE -> Triple(R.array.lines_gentle_pass, R.array.lines_gentle_hold, R.array.lines_gentle_ask)
            Personality.BLUNT -> Triple(R.array.lines_blunt_pass, R.array.lines_blunt_hold, R.array.lines_blunt_ask)
            Personality.PLAYFUL -> Triple(R.array.lines_playful_pass, R.array.lines_playful_hold, R.array.lines_playful_ask)
            Personality.WITTY -> Triple(R.array.lines_witty_pass, R.array.lines_witty_hold, R.array.lines_witty_ask)
            Personality.ENCOURAGING -> Triple(R.array.lines_encouraging_pass, R.array.lines_encouraging_hold, R.array.lines_encouraging_ask)
            Personality.REFLECTIVE -> Triple(R.array.lines_reflective_pass, R.array.lines_reflective_hold, R.array.lines_reflective_ask)
            Personality.SCEPTICAL -> Triple(R.array.lines_sceptical_pass, R.array.lines_sceptical_hold, R.array.lines_sceptical_ask)
            Personality.CONCISE -> Triple(R.array.lines_concise_pass, R.array.lines_concise_hold, R.array.lines_concise_ask)
        }
        if (kind == LineKind.PASS) pass else if (kind == LineKind.HOLD) hold else ask
    }
}
