package app.latch.ui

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
    val appInfo: () -> Unit = {},
    val done: () -> Unit = {},
)

/** Shown on first run, and again from the Gatekeeper tab as [firstRun] false. */
@Composable
fun SetupScreen(p: Permissions, firstRun: Boolean, on: SetupActions) {
    Column(Modifier.fillMaxSize().background(Ink.Pine).safeDrawingPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Bolt(listOf(p.usage, p.overlay, p.notifications, p.battery).count { it } / 4f, "Setup progress", Modifier.padding(top = 20.dp), height = 96.dp)
            Column(Modifier.padding(horizontal = Side).padding(top = 24.dp, bottom = 24.dp)) {
                Text(if (firstRun) "Put a latch on the apps that take too much" else "Permissions", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                Text("Latch needs your phone's help with a few things.", Modifier.padding(top = 10.dp, bottom = 20.dp), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Step("See which app is open", "Usage access. This is how time is counted.", p.usage, on.usage)
                    Step("Show the closed door", "Display over other apps. This is how an app is covered.", p.overlay, on.overlay)
                    Step("Tell you when focus ends", "Notifications. Also shows that Latch is on.", p.notifications, on.notifications)
                    Step("Keep running", "Turn off battery limits for Latch, so your phone doesn't put it to sleep.", p.battery, on.battery)
                }
                if (!p.canGuard) {
                    SectionTitle("Is a switch greyed out?")
                    Note("Android holds back these permissions for apps installed from a file. Try the switch once, then open App info, tap the three dots at the top right and choose \"Allow restricted settings\".")
                    QuietButton("Open App info", Modifier.offset(x = (-12).dp), onClick = on.appInfo)
                }
            }
        }
        PrimaryButton(if (firstRun) "Start using Latch" else "Done", Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 12.dp), enabled = p.canGuard || !firstRun, onClick = on.done)
    }
}

@Composable
private fun Step(title: String, note: String, done: Boolean, onClick: () -> Unit) {
    Panel(onClick = if (done) null else onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Note(note)
            }
            Text(if (done) "On" else "Turn on", color = if (done) Ink.Brass else Ink.Lichen, style = MaterialTheme.typography.labelLarge)
        }
    }
}
