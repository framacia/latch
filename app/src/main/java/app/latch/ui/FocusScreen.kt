package app.latch.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import app.latch.core.*
import app.latch.system.InstalledApp
import java.time.Instant
import java.time.ZoneId

@Composable
fun FocusSetup(f: FocusSettings, installed: List<InstalledApp>?, onChange: ((FocusSettings) -> FocusSettings) -> Unit, onStart: () -> Unit, onClose: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    if (picking) return AppPicker(installed, f.apps, onDone = { a -> onChange { it.copy(apps = a) }; picking = false }, onClose = { picking = false })
    val total = if (f.pomodoro) f.rounds * (25 + BREAK_MINUTES) - BREAK_MINUTES else f.minutes
    Page("Focus", onClose, bottom = {
        PrimaryButton("Start ${minutesText(total)}", Modifier.fillMaxWidth(), enabled = f.apps.isNotEmpty(), onClick = onStart)
    }) {
        Choice(listOf(false to "Timer", true to "Pomodoro"), f.pomodoro) { p -> onChange { it.copy(pomodoro = p) } }
        Spacer(Modifier.height(24.dp))
        if (f.pomodoro) {
            Stepper(if (f.rounds == 1) "1 round" else "${f.rounds} rounds", "rounds", { onChange { it.copy(rounds = it.rounds - 1) } }, { onChange { it.copy(rounds = it.rounds + 1) } }, canLess = f.rounds > 1, canMore = f.rounds < 8)
            Note("25 minutes of focus, then a 5-minute break with your apps open.", Modifier.padding(top = 10.dp))
        } else {
            Stepper(minutesText(f.minutes), "time", { onChange { it.copy(minutes = it.minutes - 5) } }, { onChange { it.copy(minutes = it.minutes + 5) } }, canLess = f.minutes > 5, canMore = f.minutes < 180)
        }
        SectionTitle("Close these apps")
        Panel(onClick = { picking = true }) {
            if (f.apps.isEmpty()) Text("Choose apps", color = Ink.Lichen, style = MaterialTheme.typography.titleMedium)
            else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { f.apps.take(6).forEach { AppIcon(it, 32.dp) } }
                Text(appNames(f.apps), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun FocusRunning(s: Session, onPause: () -> Unit, onResume: () -> Unit, onEnd: () -> Unit, onMinimise: () -> Unit) {
    val now = rememberNow()
    val phase = phaseAt(s, now)
    val sky = skyAt(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour)
    var ending by remember { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    val (label, left) = when (phase) {
        is Phase.Focus -> (if (s.pomodoro) "Round ${phase.round} of ${s.rounds}" else "Focus") to phase.leftMs
        is Phase.Break -> "Break" to phase.leftMs
        Phase.Done -> "Finished" to 0L
    }
    val whole = (if (phase is Phase.Break) BREAK_MINUTES else s.focusMinutes) * 60_000f
    Box(Modifier.fillMaxSize()) {
        Landscape(sky, 1f - left / whole)
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = Side), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(0.42f))
            Text(if (s.pausedAt != null) "On pause" else label, color = sky.ink, style = MaterialTheme.typography.titleMedium)
            ClockText(formatClock(left), MaterialTheme.typography.displayLarge, color = sky.ink)
            Text(if (phase is Phase.Break) "Your apps are open" else "${appNames(s.apps)} closed", color = sky.ink, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(0.58f))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                SceneButton("End", Modifier.weight(1f)) { ending = true }
                SceneButton(if (s.pausedAt != null) "Resume" else "Pause", Modifier.weight(1f)) { if (s.pausedAt != null) onResume() else onPause() }
            }
            TextButton(onMinimise, Modifier.heightIn(min = 48.dp).padding(vertical = 4.dp)) { Text("Keep running in the background", color = Ink.Text, style = MaterialTheme.typography.labelLarge) }
        }
    }
    if (ending) AlertDialog(
        { ending = false }, containerColor = Ink.Moss,
        title = { Text("End this session?", style = MaterialTheme.typography.titleLarge) },
        text = { Text("${formatClock(left)} left. The time you've done still counts.", style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { QuietButton("Keep going") { ending = false } },
        dismissButton = { QuietButton("End session", color = Ink.Brick) { ending = false; onEnd() } },
    )
}

@Composable
private fun SceneButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    Button(onClick, modifier.heightIn(min = 54.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(Ink.Pine.copy(alpha = 0.82f), Ink.Text)) { Text(text, style = MaterialTheme.typography.labelLarge) }
}
