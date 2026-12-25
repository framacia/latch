package app.latch.ui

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

class GatekeeperActions(
    val change: ((GatekeeperSettings) -> GatekeeperSettings) -> Unit = {},
    val chat: () -> Unit = {},
    val openKey: () -> Unit = {},
    val openPermissions: () -> Unit = {},
)

@Composable
fun GatekeeperScreen(s: GatekeeperSettings, hasKey: Boolean, on: GatekeeperActions) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Side).padding(bottom = 24.dp)) {
        ScreenTitle(s.name.ifBlank { "Gatekeeper" })
        Note("Who you talk to when an app is closed.")
        Spacer(Modifier.height(16.dp))
        if (hasKey) PrimaryButton("Talk now", Modifier.fillMaxWidth(), onClick = on.chat)
        else Panel(onClick = on.openKey) {
            Text("Add a Claude API key", color = Ink.Lichen, style = MaterialTheme.typography.titleMedium)
            Note("Without one, there's no conversation: you wait a minute and get a 5-minute Pass.")
        }

        Spacer(Modifier.height(20.dp))
        SavedField(s.name, { v -> on.change { it.copy(name = v.trim().ifBlank { "Gatekeeper" }) } }, "Name")

        SectionTitle("Strictness")
        Text(strictnessLabel(s.strictness), style = MaterialTheme.typography.headlineMedium)
        Note("Passes up to ${minutesText(longestPass(s.strictness))}")
        Slider(s.strictness.toFloat(), { v -> on.change { it.copy(strictness = v.roundToInt()) } }, Modifier.semantics { stateDescription = strictnessLabel(s.strictness) }, valueRange = 1f..5f, steps = 3,
            colors = SliderDefaults.colors(thumbColor = Ink.Brass, activeTrackColor = Ink.Brass, inactiveTrackColor = Ink.Moss, activeTickColor = Ink.BrassDark, inactiveTickColor = Ink.Muted))

        SectionTitle("Personality")
        Personality.entries.forEach { p ->
            val on1 = p == s.personality
            Row(Modifier.fillMaxWidth().selectable(on1, role = Role.RadioButton) { on.change { it.copy(personality = p) } }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(p.label, style = MaterialTheme.typography.titleMedium)
                    Note(p.sample)
                }
                RadioButton(on1, null, colors = RadioButtonDefaults.colors(Ink.Lichen, Ink.Muted))
            }
        }

        SectionTitle("Your goals")
        SavedField(s.goals, { v -> on.change { it.copy(goals = v) } }, "What you want more time for", "Read before bed, finish the garden", 3)
        SectionTitle("How to talk to you")
        SavedField(s.instructions, { v -> on.change { it.copy(instructions = v) } }, "Anything else to keep in mind", "Remind me about my deadline on Friday", 3)

        SectionTitle("Setup")
        Panel(onClick = on.openKey) {
            Text("Claude key and model", style = MaterialTheme.typography.titleMedium)
            Note(if (hasKey) "Key saved. ${MODELS.firstOrNull { it.id == s.model }?.label ?: s.model}" else "No key yet")
        }
        Spacer(Modifier.height(10.dp))
        Panel(onClick = on.openPermissions) {
            Text("Permissions", style = MaterialTheme.typography.titleMedium)
            Note("What Latch needs from your phone")
        }
    }
}

@Composable
fun KeyPage(model: String, hasKey: Boolean, check: KeyCheck, onSave: (String) -> Unit, onRemove: () -> Unit, onModel: (String) -> Unit, onClose: () -> Unit) {
    var key by remember { mutableStateOf("") }
    val uri = LocalUriHandler.current
    Page("Claude", onClose) {
        SectionTitle("API key", Modifier.padding(top = 0.dp))
        Note("Check-ins are answered by Claude through your own API account. It's billed per use, separately from a Claude subscription. The key is encrypted on this phone.")
        QuietButton("Get a key at platform.claude.com", Modifier.offset(x = (-12).dp)) { uri.openUri("https://platform.claude.com/settings/keys") }
        Field(key, { key = it.trim() }, if (hasKey) "Replace the saved key" else "Paste your key", placeholder = "sk-ant-…", visual = PasswordVisualTransformation(),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        Spacer(Modifier.height(12.dp))
        PrimaryButton(if (check == KeyCheck.Checking) "Checking…" else "Save and test key", Modifier.fillMaxWidth(), enabled = key.isNotBlank() && check != KeyCheck.Checking) { onSave(key) }
        when (check) {
            KeyCheck.Works -> Note("It works. Your Gatekeeper is ready.", Modifier.padding(top = 10.dp), color = Ink.Lichen)
            is KeyCheck.Failed -> Note(troubleText(check.trouble, "Claude"), Modifier.padding(top = 10.dp), color = Ink.Brick)
            else -> if (hasKey) QuietButton("Remove saved key", Modifier.offset(x = (-12).dp), color = Ink.Brick, onClick = onRemove)
        }

        SectionTitle("Model")
        MODELS.forEach { m ->
            Row(Modifier.fillMaxWidth().selectable(m.id == model, role = Role.RadioButton) { onModel(m.id) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(m.label, style = MaterialTheme.typography.titleMedium)
                    Note(m.note)
                }
                RadioButton(m.id == model, null, colors = RadioButtonDefaults.colors(Ink.Lichen, Ink.Muted))
            }
        }

        SectionTitle("What Claude sees")
        Note("The app you want, why it's closed, the time, today's Passes and Holds for it, your goals and instructions, and what you type. Your screen time and other apps are never sent.")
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
                QuietButton("Try again", onClick = onRetry)
            }
        }
        MessageBox("Say what's on your mind", enabled = !thinking && trouble == null, onSend = onSend)
    }
}
