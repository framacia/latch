package app.latch.ui

import androidx.compose.ui.res.stringResource
import app.latch.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.latch.ai.MODELS
import app.latch.core.*
import kotlin.math.roundToInt

sealed interface KeyCheck {
    data object Idle : KeyCheck
    data object Checking : KeyCheck
    data object Works : KeyCheck
    data class Failed(val trouble: Trouble) : KeyCheck
}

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

@Composable
fun GatekeeperScreen(s: GatekeeperSettings, hasKey: Boolean, on: GatekeeperActions) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Side).padding(bottom = 24.dp)) {
        ScreenTitle(keeperName(s))
        Note(stringResource(R.string.keeper_note))
        Spacer(Modifier.height(16.dp))
        if (hasKey) PrimaryButton(stringResource(R.string.talk_now), Modifier.fillMaxWidth(), onClick = on.chat)
        else Panel(onClick = on.openKey) {
            Text(stringResource(R.string.add_key), color = Ink.Lichen, style = MaterialTheme.typography.titleMedium)
            Note(stringResource(R.string.add_key_note))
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
            val on1 = p == s.personality
            Row(Modifier.fillMaxWidth().selectable(on1, role = Role.RadioButton) { on.change { it.copy(personality = p) } }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(p.label()), style = MaterialTheme.typography.titleMedium)
                    Note(stringResource(p.sample()))
                }
                RadioButton(on1, null, colors = RadioButtonDefaults.colors(Ink.Lichen, Ink.Muted))
            }
        }

        SectionTitle(stringResource(R.string.your_goals))
        SavedField(s.goals, { v -> on.change { it.copy(goals = v) } }, stringResource(R.string.goals_label), stringResource(R.string.goals_hint), 3)
        SectionTitle(stringResource(R.string.how_to_talk))
        SavedField(s.instructions, { v -> on.change { it.copy(instructions = v) } }, stringResource(R.string.how_label), stringResource(R.string.how_hint), 3)

        SectionTitle(stringResource(R.string.setup))
        Panel(onClick = on.openKey) {
            Text(stringResource(R.string.key_and_model), style = MaterialTheme.typography.titleMedium)
            Note(if (hasKey) stringResource(R.string.key_saved, MODELS.firstOrNull { it.id == s.model }?.label ?: s.model) else stringResource(R.string.no_key))
        }
        Spacer(Modifier.height(10.dp))
        Panel(onClick = on.openPermissions) {
            Text(stringResource(R.string.permissions), style = MaterialTheme.typography.titleMedium)
            Note(stringResource(R.string.permissions_note))
        }
    }
}

@Composable
fun KeyPage(model: String, hasKey: Boolean, check: KeyCheck, onSave: (String) -> Unit, onRemove: () -> Unit, onModel: (String) -> Unit, onClose: () -> Unit) {
    var key by remember { mutableStateOf("") }
    val uri = LocalUriHandler.current
    Page("Claude", onClose) {
        SectionTitle(stringResource(R.string.api_key), Modifier.padding(top = 0.dp))
        Note(stringResource(R.string.api_key_note))
        QuietButton(stringResource(R.string.get_key), Modifier.offset(x = (-12).dp)) { uri.openUri("https://platform.claude.com/settings/keys") }
        Field(key, { key = it.trim() }, stringResource(if (hasKey) R.string.replace_key else R.string.paste_key), placeholder = "sk-ant-…", visual = PasswordVisualTransformation(),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        Spacer(Modifier.height(12.dp))
        PrimaryButton(stringResource(if (check == KeyCheck.Checking) R.string.checking else R.string.save_key), Modifier.fillMaxWidth(), enabled = key.isNotBlank() && check != KeyCheck.Checking) { onSave(key) }
        when (check) {
            KeyCheck.Works -> Note(stringResource(R.string.key_works), Modifier.padding(top = 10.dp), color = Ink.Lichen)
            is KeyCheck.Failed -> Note(troubleText(check.trouble, "Claude"), Modifier.padding(top = 10.dp), color = Ink.Brick)
            else -> if (hasKey) QuietButton(stringResource(R.string.remove_key), Modifier.offset(x = (-12).dp), color = Ink.Brick, onClick = onRemove)
        }

        SectionTitle(stringResource(R.string.model))
        MODELS.forEach { m ->
            Row(Modifier.fillMaxWidth().selectable(m.id == model, role = Role.RadioButton) { onModel(m.id) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(m.label, style = MaterialTheme.typography.titleMedium)
                    Note(stringResource(m.note))
                }
                RadioButton(m.id == model, null, colors = RadioButtonDefaults.colors(Ink.Lichen, Ink.Muted))
            }
        }

        SectionTitle(stringResource(R.string.claude_sees))
        Note(stringResource(R.string.claude_sees_note))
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
