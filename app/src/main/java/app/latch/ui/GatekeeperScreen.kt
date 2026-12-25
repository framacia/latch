package app.latch.ui

import androidx.compose.ui.res.stringResource
import app.latch.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.latch.ai.MODELS
import app.latch.core.*
import kotlin.math.roundToInt

@Composable
fun keeperName(s: GatekeeperSettings): String = s.name.ifBlank { stringResource(R.string.keeper) }

@Composable
private fun strictnessLabel(level: Int) = stringResource(listOf(R.string.strict_1, R.string.strict_2, R.string.strict_3, R.string.strict_4, R.string.strict_5)[level.coerceIn(1, 5) - 1])

private fun Personality.label() = when (this) {
    Personality.GENTLE -> R.string.p_gentle
    Personality.BLUNT -> R.string.p_blunt
    Personality.PLAYFUL -> R.string.p_playful
    Personality.WITTY -> R.string.p_witty
    Personality.ENCOURAGING -> R.string.p_encouraging
    Personality.REFLECTIVE -> R.string.p_reflective
    Personality.SCEPTICAL -> R.string.p_sceptical
    Personality.CONCISE -> R.string.p_concise
}

/** One line in that voice, to choose by ear. */
private fun Personality.sample() = when (this) {
    Personality.GENTLE -> R.string.s_gentle
    Personality.BLUNT -> R.string.s_blunt
    Personality.PLAYFUL -> R.string.s_playful
    Personality.WITTY -> R.string.s_witty
    Personality.ENCOURAGING -> R.string.s_encouraging
    Personality.REFLECTIVE -> R.string.s_reflective
    Personality.SCEPTICAL -> R.string.s_sceptical
    Personality.CONCISE -> R.string.s_concise
}

class GatekeeperActions(
    val change: ((GatekeeperSettings) -> GatekeeperSettings) -> Unit = {},
    val chat: () -> Unit = {},
    val openKey: () -> Unit = {},
    val openPermissions: () -> Unit = {},
)

/** [ready] is true once the chosen way of thinking works: a saved key, or a downloaded model. */
@Composable
fun GatekeeperScreen(s: GatekeeperSettings, ready: Boolean, phoneModel: String?, on: GatekeeperActions) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Side).padding(bottom = 24.dp)) {
        ScreenTitle(keeperName(s))
        Note(stringResource(R.string.keeper_note))
        Spacer(Modifier.height(16.dp))
        val unfinished = s.brain == Brain.PHONE && !ready
        if (s.brain == Brain.CLAUDE && ready) PrimaryButton(stringResource(R.string.talk_now), Modifier.fillMaxWidth(), onClick = on.chat)
        else if (!ready) Panel(onClick = on.openKey) {
            Text(stringResource(if (unfinished) R.string.finish_download else R.string.add_key), color = Ink.Lichen, style = MaterialTheme.typography.titleMedium)
            Note(stringResource(if (unfinished) R.string.finish_download_note else R.string.add_key_note))
        }

        Spacer(Modifier.height(20.dp))
        SavedField(s.name, { v -> on.change { it.copy(name = v.trim()) } }, stringResource(R.string.name), stringResource(R.string.keeper))

        SectionTitle(stringResource(R.string.strictness))
        val level = strictnessLabel(s.strictness)
        Text(level, style = MaterialTheme.typography.headlineMedium)
        Note(stringResource(R.string.passes_up_to, minutesText(longestPass(s.strictness))))
        Slider(s.strictness.toFloat(), { v -> on.change { it.copy(strictness = v.roundToInt()) } }, Modifier.semantics { stateDescription = level }, valueRange = 1f..5f, steps = 3,
            colors = SliderDefaults.colors(thumbColor = Ink.Brass, activeTrackColor = Ink.Brass, inactiveTrackColor = Ink.Moss, activeTickColor = Ink.BrassDark, inactiveTickColor = Ink.Muted))

        SectionTitle(stringResource(R.string.personality))
        Personality.entries.forEach { p ->
            Option(p == s.personality, stringResource(p.label()), stringResource(p.sample())) { on.change { it.copy(personality = p) } }
        }

        // Only Claude can take these into account.
        if (s.brain == Brain.CLAUDE) {
            SectionTitle(stringResource(R.string.your_goals))
            SavedField(s.goals, { v -> on.change { it.copy(goals = v) } }, stringResource(R.string.goals_label), stringResource(R.string.goals_hint), 3)
            SectionTitle(stringResource(R.string.how_to_talk))
            SavedField(s.instructions, { v -> on.change { it.copy(instructions = v) } }, stringResource(R.string.how_label), stringResource(R.string.how_hint), 3)
        }

        SectionTitle(stringResource(R.string.setup))
        Panel(onClick = on.openKey) {
            Text(stringResource(R.string.key_and_model), style = MaterialTheme.typography.titleMedium)
            Note(when (s.brain) {
                Brain.NONE -> stringResource(R.string.brain_none)
                Brain.PHONE -> stringResource(R.string.phone_ready_note, phoneModel.orEmpty()).trim()
                Brain.CLAUDE -> if (ready) stringResource(R.string.key_saved, MODELS.firstOrNull { it.id == s.model }?.label ?: s.model) else stringResource(R.string.no_key)
            })
        }
        Spacer(Modifier.height(10.dp))
        Panel(onClick = on.openPermissions) {
            Text(stringResource(R.string.permissions), style = MaterialTheme.typography.titleMedium)
            Note(stringResource(R.string.permissions_note))
        }
    }
}

@Composable
fun ChatPage(keeper: String, turns: List<Turn>, thinking: Boolean, trouble: Trouble?, onSend: (String) -> Unit, onRetry: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Ink.Pine).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(keeper, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            CloseButton(onClose)
        }
        ChatLog(turns, thinking, keeper, Modifier.weight(1f)) {
            if (trouble != null) Panel {
                Text(troubleText(trouble, keeper), style = MaterialTheme.typography.bodyLarge)
                QuietButton(stringResource(R.string.try_again), onClick = onRetry)
            }
        }
        MessageBox(stringResource(R.string.chat_hint), enabled = !thinking && trouble == null, onSend = onSend)
    }
}
