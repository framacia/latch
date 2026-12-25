package app.latch.ui

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import app.latch.R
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
        ScreenTitle(stringResource(R.string.limits))
        Note(stringResource(R.string.limits_note))

        SectionTitle(stringResource(R.string.daily_limits))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            config.limits.forEach { l ->
                Panel(onClick = { on.openLimit(l) }) {
                    IconRow(l.apps)
                    Text(appNames(l.apps), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
                    Note(limitText(l))
                    if (isLocked(l, here, usage)) Note(stringResource(R.string.closed_midnight), color = Ink.Brass)
                }
            }
            SecondaryButton(stringResource(R.string.add_limit), Modifier.fillMaxWidth(), onClick = on.addLimit)
        }

        SectionTitle(stringResource(R.string.blocked_hours))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            config.hours.forEach { h ->
                Panel(onClick = { on.openHours(h) }) {
                    IconRow(h.apps)
                    Text(h.name.ifBlank { stringResource(R.string.blocked_hours) }, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
                    Note(stringResource(R.string.hours_range, minuteText(h.startMinute), minuteText(h.endMinute), daysText(h.days)))
                    h.activeUntil(here)?.let { Note(stringResource(R.string.on_until, atTime(it)), color = Ink.Brass) }
                }
            }
            SecondaryButton(stringResource(R.string.add_hours), Modifier.fillMaxWidth(), onClick = on.addHours)
        }
    }
}

@Composable
fun limitText(l: AppLimit): String {
    val how = when {
        l.apps.size == 1 -> R.string.limit_one
        l.shared -> R.string.limit_shared
        else -> R.string.limit_each
    }
    return stringResource(how, minutesText(l.minutes), daysText(l.days))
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
        if (apps.isEmpty()) Text(stringResource(R.string.choose_apps), color = Ink.Lichen, style = MaterialTheme.typography.titleMedium)
        else {
            IconRow(apps)
            Text(appNames(apps), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
            if (!locked) Note(stringResource(R.string.tap_to_change), color = Ink.Lichen)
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
    Page(stringResource(if (initial == null) R.string.new_limit else R.string.daily_limit), onClose, bottom = {
        if (locked) Note(stringResource(R.string.limit_locked), color = Ink.Brass)
        else {
            PrimaryButton(stringResource(R.string.save_limit), Modifier.fillMaxWidth(), enabled = apps.isNotEmpty()) {
                onSave(AppLimit(initial?.id ?: UUID.randomUUID().toString(), apps, minutes, shared && apps.size > 1, days))
            }
            if (initial != null) QuietButton(stringResource(R.string.delete_limit), Modifier.align(Alignment.CenterHorizontally), color = Ink.Brick, onClick = onDelete)
        }
    }) {
        AppsField(apps, locked) { picking = true }
        SectionTitle(stringResource(R.string.time_per_day))
        Stepper(minutesText(minutes), stringResource(R.string.time_per_day).lowercase(), { minutes = stepDown(minutes) }, { minutes = stepUp(minutes) }, canLess = !locked && minutes > 1, canMore = !locked && minutes < 8 * 60)
        if (apps.size > 1 && !locked) {
            Spacer(Modifier.height(16.dp))
            Choice(listOf(false to stringResource(R.string.each_app), true to stringResource(R.string.shared)), shared) { shared = it }
            Note(if (shared) stringResource(R.string.shared_note, apps.size, minutesText(minutes)) else stringResource(R.string.each_note, minutesText(minutes)), Modifier.padding(top = 10.dp))
        }
        SectionTitle(stringResource(R.string.days))
        DayPicker(days) { if (!locked) days = it }
    }
}

private fun stepUp(m: Int) = if (m < 5) m + 1 else if (m < 60) m + 5 else m + 15
private fun stepDown(m: Int) = if (m <= 5) m - 1 else if (m <= 60) m - 5 else m - 15

@Composable
fun HoursEditor(initial: BlockedHours?, installed: List<InstalledApp>?, locked: Boolean, onSave: (BlockedHours) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val windDown = stringResource(R.string.wind_down)
    var name by remember { mutableStateOf(initial?.name ?: windDown) }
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
    Page(stringResource(if (initial == null) R.string.new_hours else R.string.blocked_hours), onClose, bottom = {
        if (locked) Note(stringResource(R.string.hours_locked), color = Ink.Brass)
        else {
            if (start == end) Note(stringResource(R.string.same_time), color = Ink.Brick)
            PrimaryButton(stringResource(R.string.save_hours), Modifier.fillMaxWidth(), enabled = apps.isNotEmpty() && start != end) {
                onSave(BlockedHours(initial?.id ?: UUID.randomUUID().toString(), name.trim(), apps, start, end, days))
            }
            if (initial != null) QuietButton(stringResource(R.string.delete_hours), Modifier.align(Alignment.CenterHorizontally), color = Ink.Brick, onClick = onDelete)
        }
    }) {
        if (!locked) { Field(name, { name = it }, stringResource(R.string.name)); Spacer(Modifier.height(14.dp)) }
        AppsField(apps, locked) { picking = true }
        SectionTitle(stringResource(R.string.closed_from))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(minuteText(start), Modifier.weight(1f), enabled = !locked) { clock = true }
            Note(stringResource(R.string.until))
            SecondaryButton(minuteText(end), Modifier.weight(1f), enabled = !locked) { clock = false }
        }
        if (end < start) Note(stringResource(R.string.next_morning), Modifier.padding(top = 10.dp))
        SectionTitle(stringResource(if (end < start) R.string.nights else R.string.days))
        DayPicker(days) { if (!locked) days = it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(minute: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    val is24 = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
    val state = rememberTimePickerState(minute / 60, minute % 60, is24)
    AlertDialog(onClose, containerColor = Ink.Moss,
        confirmButton = { QuietButton(stringResource(R.string.set_time)) { onPick(state.hour * 60 + state.minute) } },
        dismissButton = { QuietButton(stringResource(R.string.cancel), color = Ink.Muted, onClick = onClose) },
        text = { Box(Modifier.fillMaxWidth(), Alignment.Center) { TimePicker(state, colors = TimePickerDefaults.colors(clockDialColor = Ink.Pine, timeSelectorUnselectedContainerColor = Ink.Pine)) } })
}

@Composable
fun AppPicker(installed: List<InstalledApp>?, selected: List<String>, onDone: (List<String>) -> Unit, onClose: () -> Unit) {
    var chosen by remember { mutableStateOf(selected.toSet()) }
    var query by remember { mutableStateOf("") }
    // Chosen apps first, in the order they had when the list opened, so rows don't jump under your finger.
    val ordered = remember(installed) { installed.orEmpty().sortedBy { it.pkg !in selected } }
    Column(Modifier.fillMaxSize().background(Ink.Pine).safeDrawingPadding()) {
        ScreenTitle(stringResource(R.string.choose_apps), Modifier.padding(horizontal = Side)) { CloseButton(onClose) }
        Field(query, { query = it }, stringResource(R.string.search), Modifier.padding(horizontal = Side))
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
            if (installed == null) item { Note(stringResource(R.string.looking_up), Modifier.padding(horizontal = Side)) }
            else if (shown.isEmpty()) item { Note(stringResource(R.string.no_match, query), Modifier.padding(horizontal = Side)) }
        }
        PrimaryButton(if (chosen.isEmpty()) stringResource(R.string.choose_one) else pluralStringResource(R.plurals.use_apps, chosen.size, chosen.size), Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 12.dp), enabled = chosen.isNotEmpty()) {
            // Keep the order apps were in; add new ones after.
            onDone(selected.filter { it in chosen } + ordered.map { it.pkg }.filter { it in chosen && it !in selected })
        }
    }
}
