package app.latch.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.latch.R
import app.latch.ai.Fetch
import app.latch.ai.MODELS
import app.latch.ai.PhoneModel
import app.latch.core.*

sealed interface KeyCheck {
    data object Idle : KeyCheck
    data object Checking : KeyCheck
    data object Works : KeyCheck
    data class Failed(val trouble: Trouble) : KeyCheck
}

/** Trying the downloaded model on this phone. */
sealed interface Trial {
    data object Idle : Trial
    data object Running : Trial
    data class Works(val seconds: Int) : Trial
    data object Failed : Trial
}

class BrainState(
    val settings: GatekeeperSettings,
    val hasKey: Boolean = false,
    val keyCheck: KeyCheck = KeyCheck.Idle,
    /** The phone's memory in bytes; 0 when it can't run models at all. */
    val ram: Long = 0,
    val downloads: Map<PhoneModel, Fetch> = PhoneModel.entries.associateWith { Fetch.Absent() },
    val trial: Trial = Trial.Idle,
    val metered: Boolean = false,
)

class BrainActions(
    val brain: (Brain) -> Unit = {},
    val saveKey: (String) -> Unit = {},
    val removeKey: () -> Unit = {},
    val claudeModel: (String) -> Unit = {},
    val phoneModel: (PhoneModel) -> Unit = {},
    val download: (PhoneModel) -> Unit = {},
    val pause: (PhoneModel) -> Unit = {},
    val delete: (PhoneModel) -> Unit = {},
    val tryIt: () -> Unit = {},
    val close: () -> Unit = {},
)

/** Choosing who thinks at the door, and setting that up. */
@Composable
fun BrainPage(s: BrainState, on: BrainActions) = Page(stringResource(R.string.key_and_model), on.close) {
    val brain = s.settings.brain
    Option(brain == Brain.PHONE, stringResource(R.string.brain_phone), stringResource(R.string.brain_phone_note)) { on.brain(Brain.PHONE) }
    Option(brain == Brain.CLAUDE, stringResource(R.string.brain_claude), stringResource(R.string.brain_claude_note)) { on.brain(Brain.CLAUDE) }
    Option(brain == Brain.NONE, stringResource(R.string.brain_none), stringResource(R.string.brain_none_note)) { on.brain(Brain.NONE) }
    when (brain) {
        Brain.PHONE -> OnPhone(s, on)
        Brain.CLAUDE -> WithClaude(s, on)
        Brain.NONE -> Unit
    }
}

@Composable
private fun OnPhone(s: BrainState, on: BrainActions) {
    val chosen = PhoneModel.of(s.settings.phoneModel, s.ram)
    SectionTitle(stringResource(R.string.model))
    if (chosen == null) return Note(stringResource(R.string.phone_cant))
    val suggested = PhoneModel.suggestedFor(s.ram)
    PhoneModel.entries.forEach { m ->
        val fits = s.ram >= m.needsRam
        val about = stringResource(if (m == PhoneModel.LARGE) R.string.model_large else R.string.model_small)
        Option(m == chosen, m.label, listOfNotNull(
            "$about.",
            stringResource(R.string.model_size, size(m.bytes), size(m.bytes + m.workspace)) + ".",
            when { !fits -> stringResource(R.string.too_big) + "."; m == suggested -> stringResource(R.string.suits_phone) + "."; else -> null },
        ).joinToString(" "), enabled = fits) { on.phoneModel(m) }
    }
    Spacer(Modifier.height(8.dp))
    Panel { Download(chosen, s, on) }
    SectionTitle(stringResource(R.string.how_it_works))
    Note(stringResource(R.string.phone_sees_note))
}

@Composable
private fun ColumnScope.Download(m: PhoneModel, s: BrainState, on: BrainActions) {
    @Composable fun bar(done: Long) = LinearProgressIndicator({ (done.toFloat() / m.bytes).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(vertical = 10.dp), color = Ink.Brass, trackColor = Ink.Pine, drawStopIndicator = {})
    when (val d = s.downloads.getValue(m)) {
        is Fetch.Loading -> {
            Text(stringResource(R.string.downloading, size(d.done), size(m.bytes)), style = MaterialTheme.typography.titleMedium)
            bar(d.done)
            Note(stringResource(R.string.keep_open))
            QuietButton(stringResource(R.string.stop_download), Modifier.offset(x = (-12).dp), onClick = { on.pause(m) })
        }
        Fetch.Checking -> Text(stringResource(R.string.checking_file), style = MaterialTheme.typography.titleMedium)
        Fetch.Ready -> {
            val running = s.trial == Trial.Running
            Text(when (val t = s.trial) {
                Trial.Idle -> stringResource(R.string.trial_ready)
                Trial.Running -> stringResource(R.string.trial_running)
                is Trial.Works -> stringResource(R.string.trial_works, secondsText(t.seconds))
                Trial.Failed -> stringResource(R.string.trial_failed)
            }, color = if (s.trial == Trial.Failed) Ink.Brick else Ink.Text, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.offset(x = (-12).dp)) {
                if (!running) QuietButton(stringResource(R.string.try_it), onClick = on.tryIt)
                if (!running) QuietButton(stringResource(R.string.delete_model), color = Ink.Brick, onClick = { on.delete(m) })
            }
        }
        is Fetch.Absent, is Fetch.Failed -> {
            if (d is Fetch.Failed) Text(when (d.why) {
                Fetch.Why.CONNECTION -> stringResource(R.string.dl_connection)
                Fetch.Why.SPACE -> stringResource(R.string.dl_space, size(m.bytes + m.workspace + 200_000_000))
                Fetch.Why.DAMAGED -> stringResource(R.string.dl_damaged)
            }, Modifier.padding(bottom = 12.dp), color = Ink.Brick, style = MaterialTheme.typography.titleMedium)
            val part = (d as? Fetch.Absent)?.done ?: 0
            if (part > 0) bar(part)
            if (s.metered) Note(stringResource(R.string.on_metered, size(m.bytes - part)), Modifier.padding(bottom = 12.dp))
            PrimaryButton(if (part > 0) stringResource(R.string.resume_download) else stringResource(R.string.download, size(m.bytes)), Modifier.fillMaxWidth()) { on.download(m) }
        }
    }
}

@Composable
private fun WithClaude(s: BrainState, on: BrainActions) {
    var key by remember { mutableStateOf("") }
    val uri = LocalUriHandler.current
    val check = s.keyCheck
    SectionTitle(stringResource(R.string.api_key))
    Note(stringResource(R.string.api_key_note))
    QuietButton(stringResource(R.string.get_key), Modifier.offset(x = (-12).dp)) { uri.openUri("https://platform.claude.com/settings/keys") }
    Field(key, { key = it.trim() }, stringResource(if (s.hasKey) R.string.replace_key else R.string.paste_key), placeholder = "sk-ant-…", visual = PasswordVisualTransformation(),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
    Spacer(Modifier.height(12.dp))
    PrimaryButton(stringResource(if (check == KeyCheck.Checking) R.string.checking else R.string.save_key), Modifier.fillMaxWidth(), enabled = key.isNotBlank() && check != KeyCheck.Checking) { on.saveKey(key) }
    when (check) {
        KeyCheck.Works -> Note(stringResource(R.string.key_works), Modifier.padding(top = 10.dp), color = Ink.Lichen)
        is KeyCheck.Failed -> Note(troubleText(check.trouble, "Claude"), Modifier.padding(top = 10.dp), color = Ink.Brick)
        else -> if (s.hasKey) QuietButton(stringResource(R.string.remove_key), Modifier.offset(x = (-12).dp), color = Ink.Brick, onClick = on.removeKey)
    }

    SectionTitle(stringResource(R.string.model))
    MODELS.forEach { m -> Option(m.id == s.settings.model, m.label, stringResource(m.note)) { on.claudeModel(m.id) } }

    SectionTitle(stringResource(R.string.claude_sees))
    Note(stringResource(R.string.claude_sees_note))
}

@Composable
private fun size(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

/** One of several choices, with a line about what it means. */
@Composable
fun Option(on: Boolean, title: String, note: String, enabled: Boolean = true, onPick: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(on, enabled = enabled, role = Role.RadioButton, onClick = onPick).padding(vertical = 9.dp).alpha(if (enabled) 1f else 0.5f), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Note(note)
        }
        RadioButton(on, null, colors = RadioButtonDefaults.colors(Ink.Lichen, Ink.Muted))
    }
}
