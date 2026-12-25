package app.latch.ui

import androidx.compose.ui.res.stringResource
import app.latch.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.latch.system.Permissions

class SetupActions(
    val usage: () -> Unit = {},
    val overlay: () -> Unit = {},
    val notifications: () -> Unit = {},
    val battery: () -> Unit = {},
    val popups: () -> Unit = {},
    val autostart: () -> Unit = {},
    val appInfo: () -> Unit = {},
    val done: () -> Unit = {},
)

/** Shown on first run, and again from the Gatekeeper tab as [firstRun] false. */
@Composable
fun SetupScreen(p: Permissions, firstRun: Boolean, on: SetupActions) {
    Column(Modifier.fillMaxSize().background(Ink.Pine).safeDrawingPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Bolt(listOf(p.usage, p.overlay, p.notifications, p.battery).count { it } / 4f, stringResource(R.string.setup_progress), Modifier.padding(top = 20.dp), height = 96.dp)
            Column(Modifier.padding(horizontal = Side).padding(top = 24.dp, bottom = 24.dp)) {
                Text(stringResource(if (firstRun) R.string.setup_title else R.string.permissions), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.setup_note), Modifier.padding(top = 10.dp, bottom = 20.dp), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Step(stringResource(R.string.step_usage), stringResource(R.string.step_usage_note), p.usage, on.usage)
                    Step(stringResource(R.string.step_overlay), stringResource(R.string.step_overlay_note), p.overlay, on.overlay)
                    Step(stringResource(R.string.step_notify), stringResource(R.string.step_notify_note), p.notifications, on.notifications)
                    Step(stringResource(R.string.step_battery), stringResource(R.string.step_battery_note), p.battery, on.battery)
                    if (p.xiaomi) {
                        Step(stringResource(R.string.step_popups), stringResource(R.string.step_popups_note), p.popups, on.popups)
                        Step(stringResource(R.string.step_autostart), stringResource(R.string.step_autostart_note), p.autostart, on.autostart)
                    }
                }
                if (!p.canGuard) {
                    SectionTitle(stringResource(R.string.greyed_out))
                    Note(stringResource(R.string.greyed_note))
                    QuietButton(stringResource(R.string.app_info), Modifier.offset(x = (-12).dp), onClick = on.appInfo)
                }
            }
        }
        PrimaryButton(stringResource(if (firstRun) R.string.start_latch else R.string.done), Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 12.dp), enabled = p.canGuard || !firstRun, onClick = on.done)
    }
}

/** [done] is null when the phone doesn't tell apps whether it is on. */
@Composable
private fun Step(title: String, note: String, done: Boolean?, onClick: () -> Unit) {
    Panel(onClick = if (done == true) null else onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Note(note)
            }
            Text(stringResource(when (done) { true -> R.string.on; false -> R.string.turn_on; null -> R.string.open }), color = if (done == true) Ink.Brass else Ink.Lichen, style = MaterialTheme.typography.labelLarge)
        }
    }
}
