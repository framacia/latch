package app.latch.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.latch.core.*
import app.latch.system.InstalledApp
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class LimitsActions(
    val addLimit: () -> Unit = {},
    val addHours: () -> Unit = {},
    val openLimit: (AppLimit) -> Unit = {},
    val openHours: (BlockedHours) -> Unit = {},
)

@Composable
fun LimitsScreen(config: AppConfig, usage: Map<String, Long>, on: LimitsActions) {
    val here = Instant.ofEpochMilli(rememberNow()).atZone(ZoneId.systemDefault())
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Side).padding(bottom = 24.dp)) {
        ScreenTitle("Limits")
        Note("What closes, and when. A limit that is blocking something right now can't be changed until it opens again.")

        SectionTitle("Daily limits")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            config.limits.forEach { l ->
                Panel(onClick = { on.openLimit(l) }) {
                    IconRow(l.apps)
                    Text(appNames(l.apps), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
                    Note(limitText(l))
                    if (isLocked(l, here, usage)) Note("Closed until midnight", color = Ink.Brass)
                }
            }
            SecondaryButton("Add a daily limit", Modifier.fillMaxWidth(), onClick = on.addLimit)
        }

        SectionTitle("Blocked hours")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            config.hours.forEach { h ->
                Panel(onClick = { on.openHours(h) }) {
                    IconRow(h.apps)
                    Text(h.name.ifBlank { "Blocked hours" }, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
                    Note("${minuteText(h.startMinute)} to ${minuteText(h.endMinute)}, ${daysText(h.days)}")
                    h.activeUntil(here)?.let { Note("On until ${timeText(it)}", color = Ink.Brass) }
                }
            }
            SecondaryButton("Add blocked hours", Modifier.fillMaxWidth(), onClick = on.addHours)
        }
    }
}

fun limitText(l: AppLimit): String {
    val how = when {
        l.apps.size == 1 -> ""
        l.shared -> " together"
        else -> " each"
    }
    return "${minutesText(l.minutes)}$how, ${daysText(l.days)}"
}

@Composable
private fun IconRow(apps: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        apps.take(6).forEach { AppIcon(it, 32.dp) }
        if (apps.size > 6) Note("+${apps.size - 6}")
    }
}

@Composable
private fun AppsField(apps: List<String>, locked: Boolean, onPick: () -> Unit) {
    Panel(onClick = if (locked) null else onPick) {
        if (apps.isEmpty()) Text("Choose apps", color = Ink.Lichen, style = MaterialTheme.typography.titleMedium)
        else {
            IconRow(apps)
            Text(appNames(apps), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
            if (!locked) Note("Tap to change", color = Ink.Lichen)
        }
    }
}

@Composable
fun LimitEditor(initial: AppLimit?, installed: List<InstalledApp>?, locked: Boolean, onSave: (AppLimit) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    var apps by remember { mutableStateOf(initial?.apps.orEmpty()) }
    var minutes by remember { mutableIntStateOf(initial?.minutes ?: 30) }
    var shared by remember { mutableStateOf(initial?.shared ?: false) }
    var days by remember { mutableStateOf(initial?.days ?: EVERY_DAY) }
    var picking by remember { mutableStateOf(false) }

    if (picking) return AppPicker(installed, apps, onDone = { apps = it; picking = false }, onClose = { picking = false })
    Page(if (initial == null) "New limit" else "Daily limit", onClose, bottom = {
        if (locked) Note("This limit is closed for today, so it can't be changed until midnight. To get in, open the app and check in.", color = Ink.Brass)
        else {
            PrimaryButton("Save limit", Modifier.fillMaxWidth(), enabled = apps.isNotEmpty()) {
                onSave(AppLimit(initial?.id ?: UUID.randomUUID().toString(), apps, minutes, shared && apps.size > 1, days))
            }
            if (initial != null) QuietButton("Delete limit", Modifier.align(Alignment.CenterHorizontally), color = Ink.Brick, onClick = onDelete)
        }
    }) {
        AppsField(apps, locked) { picking = true }
        SectionTitle("Time per day")
        Stepper(minutesText(minutes), "time per day", { minutes = stepDown(minutes) }, { minutes = stepUp(minutes) }, canLess = !locked && minutes > 1, canMore = !locked && minutes < 8 * 60)
        if (apps.size > 1 && !locked) {
            Spacer(Modifier.height(16.dp))
            Choice(listOf(false to "Each app", true to "Shared"), shared) { shared = it }
            Note(if (shared) "All ${apps.size} apps use up the same ${minutesText(minutes)}." else "Every app gets its own ${minutesText(minutes)}.", Modifier.padding(top = 10.dp))
        }
        SectionTitle("Days")
        DayPicker(days) { if (!locked) days = it }
    }
}

private fun stepUp(m: Int) = if (m < 5) m + 1 else if (m < 60) m + 5 else m + 15
private fun stepDown(m: Int) = if (m <= 5) m - 1 else if (m <= 60) m - 5 else m - 15

@Composable
fun HoursEditor(initial: BlockedHours?, installed: List<InstalledApp>?, locked: Boolean, onSave: (BlockedHours) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "Wind down") }
    var apps by remember { mutableStateOf(initial?.apps.orEmpty()) }
    var start by remember { mutableIntStateOf(initial?.startMinute ?: (22 * 60)) }
    var end by remember { mutableIntStateOf(initial?.endMinute ?: (7 * 60)) }
    var days by remember { mutableStateOf(initial?.days ?: EVERY_DAY) }
    var picking by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf<Boolean?>(null) }

    if (picking) return AppPicker(installed, apps, onDone = { apps = it; picking = false }, onClose = { picking = false })
    clock?.let { isStart ->
        TimeDialog(if (isStart) start else end, onPick = { if (isStart) start = it else end = it; clock = null }, onClose = { clock = null })
    }
    Page(if (initial == null) "New blocked hours" else "Blocked hours", onClose, bottom = {
        if (locked) Note("These hours are on right now, so they can't be changed until they end. To get in, open the app and check in.", color = Ink.Brass)
        else {
            if (start == end) Note("Start and end can't be the same time.", color = Ink.Brick)
            PrimaryButton("Save hours", Modifier.fillMaxWidth(), enabled = apps.isNotEmpty() && start != end) {
                onSave(BlockedHours(initial?.id ?: UUID.randomUUID().toString(), name.trim(), apps, start, end, days))
            }
            if (initial != null) QuietButton("Delete hours", Modifier.align(Alignment.CenterHorizontally), color = Ink.Brick, onClick = onDelete)
        }
    }) {
        if (!locked) { Field(name, { name = it }, "Name"); Spacer(Modifier.height(14.dp)) }
        AppsField(apps, locked) { picking = true }
        SectionTitle("Closed from")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(minuteText(start), Modifier.weight(1f), enabled = !locked) { clock = true }
            Note("until")
            SecondaryButton(minuteText(end), Modifier.weight(1f), enabled = !locked) { clock = false }
        }
        if (end < start) Note("Ends the next morning.", Modifier.padding(top = 10.dp))
        SectionTitle(if (end < start) "Nights starting on" else "Days")
        DayPicker(days) { if (!locked) days = it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(minute: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    val is24 = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
    val state = rememberTimePickerState(minute / 60, minute % 60, is24)
    AlertDialog(onClose, containerColor = Ink.Moss,
        confirmButton = { QuietButton("Set time") { onPick(state.hour * 60 + state.minute) } },
        dismissButton = { QuietButton("Cancel", color = Ink.Muted, onClick = onClose) },
        text = { Box(Modifier.fillMaxWidth(), Alignment.Center) { TimePicker(state, colors = TimePickerDefaults.colors(clockDialColor = Ink.Pine, timeSelectorUnselectedContainerColor = Ink.Pine)) } })
}

@Composable
fun AppPicker(installed: List<InstalledApp>?, selected: List<String>, onDone: (List<String>) -> Unit, onClose: () -> Unit) {
    var chosen by remember { mutableStateOf(selected.toSet()) }
    var query by remember { mutableStateOf("") }
    // Chosen apps first, in the order they had when the list opened, so rows don't jump under your finger.
    val ordered = remember(installed) { installed.orEmpty().sortedBy { it.pkg !in selected } }
    Column(Modifier.fillMaxSize().background(Ink.Pine).safeDrawingPadding()) {
        ScreenTitle("Choose apps", Modifier.padding(horizontal = Side)) { CloseButton(onClose) }
        Field(query, { query = it }, "Search", Modifier.padding(horizontal = Side))
        val shown = ordered.filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) {
            items(shown, key = { it.pkg }) { app ->
                val on = app.pkg in chosen
                Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { chosen = if (it) chosen + app.pkg else chosen - app.pkg }.padding(horizontal = Side, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app.pkg, 40.dp)
                    Text(app.label, Modifier.weight(1f).padding(horizontal = 14.dp), style = MaterialTheme.typography.bodyLarge)
                    Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = Ink.Lichen, checkmarkColor = Ink.Pine, uncheckedColor = Ink.Muted))
                }
            }
            if (installed == null) item { Note("Looking up your apps…", Modifier.padding(horizontal = Side)) }
            else if (shown.isEmpty()) item { Note("No app matches \"$query\".", Modifier.padding(horizontal = Side)) }
        }
        PrimaryButton(if (chosen.isEmpty()) "Choose at least one" else if (chosen.size == 1) "Use 1 app" else "Use ${chosen.size} apps", Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 12.dp), enabled = chosen.isNotEmpty()) {
            // Keep the order apps were in; add new ones after.
            onDone(selected.filter { it in chosen } + ordered.map { it.pkg }.filter { it in chosen && it !in selected })
        }
    }
}
