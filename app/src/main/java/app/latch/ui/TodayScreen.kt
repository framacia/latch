package app.latch.ui

import androidx.compose.ui.res.stringResource
import app.latch.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.latch.core.*
import java.time.Instant
import java.time.ZoneId

data class TodayState(val config: AppConfig, val live: LiveState, val usage: Map<String, Long>, val streak: Int, val canGuard: Boolean)

class TodayActions(
    val fixPermissions: () -> Unit = {},
    val addLimit: () -> Unit = {},
    val openLimit: (AppLimit) -> Unit = {},
    val openHours: (BlockedHours) -> Unit = {},
    val endPass: (String) -> Unit = {},
    val endEmergency: () -> Unit = {},
    val openFocus: () -> Unit = {},
)

@Composable
fun TodayScreen(s: TodayState, on: TodayActions) {
    val now = rememberNow()
    val here = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    val names = LocalAppNames.current
    val limits = s.config.limits.filter { here.dayOfWeek.value in it.days }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text(dayText(here.toLocalDate()).replaceFirstChar(Char::uppercase), Modifier.padding(horizontal = Side).padding(top = 20.dp), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)

        val used = allowanceUsed(s.config, s.usage, here.dayOfWeek.value)
        if (used != null) {
            val left = limits.sumOf { l ->
                val cap = l.minutes * 60_000L
                if (l.shared) (cap - l.usedBy("", s.usage)).coerceAtLeast(0) else l.apps.sumOf { (cap - l.usedBy(it, s.usage)).coerceAtLeast(0) }
            }
            Text(
                if (left < 60_000) stringResource(R.string.bolted_today) else stringResource(R.string.time_left, durationText(left)),
                Modifier.padding(horizontal = Side).padding(top = 2.dp).semantics { heading() }, style = MaterialTheme.typography.displayMedium,
            )
            Bolt(used, stringResource(R.string.allowance_used, (used * 100).toInt()), Modifier.padding(top = 12.dp), height = 104.dp)
        } else {
            Text(stringResource(if (s.config.hours.isEmpty()) R.string.nothing_bolted else R.string.no_limits_today), Modifier.padding(horizontal = Side).padding(top = 2.dp).semantics { heading() }, style = MaterialTheme.typography.displayMedium)
            Bolt(0f, stringResource(R.string.bolt_open), Modifier.padding(top = 12.dp), height = 104.dp)
        }

        Column(Modifier.padding(horizontal = Side).padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!s.canGuard) Panel(onClick = on.fixPermissions) {
                Text(stringResource(R.string.cant_block), color = Ink.Brick, style = MaterialTheme.typography.titleMedium)
                Note(stringResource(R.string.permission_missing))
            }
            if (s.live.emergencyUntil > now) Ticket(
                kind = stringResource(R.string.kind_emergency), kindColor = Ink.BrickDeep, title = formatClock(s.live.emergencyUntil - now), detail = stringResource(R.string.all_open_until, atTime(s.live.emergencyUntil)),
                footer = { TicketButton(stringResource(R.string.close_all), on.endEmergency) },
            )
            s.live.passes.filterValues { it.endsAt > now }.forEach { (app, pass) ->
                Ticket(kind = stringResource(R.string.kind_pass), corner = names.label(app), title = formatClock(pass.endsAt - now), detail = stringResource(R.string.open_until, atTime(pass.endsAt)), footer = { TicketButton(stringResource(R.string.done_early)) { on.endPass(app) } })
            }
            s.live.holds.filterValues { it > now }.forEach { (app, until) ->
                Ticket(kind = stringResource(R.string.kind_hold), kindColor = Ink.BrickDeep, corner = names.label(app), title = formatClock(until - now), detail = stringResource(R.string.then_check_in))
            }
            s.live.session?.let { session ->
                Panel(onClick = on.openFocus) {
                    Text(stringResource(R.string.focus_session), style = MaterialTheme.typography.titleMedium)
                    Note(when (val p = phaseAt(session, now)) {
                        is Phase.Focus -> if (session.pausedAt != null) stringResource(R.string.on_pause) else stringResource(R.string.time_left, formatClock(p.leftMs))
                        is Phase.Break -> stringResource(R.string.on_break_left, formatClock(p.leftMs))
                        Phase.Done -> stringResource(R.string.finished)
                    })
                }
            }
        }

        Column(Modifier.padding(horizontal = Side)) {
            if (limits.isEmpty() && s.config.hours.isEmpty()) {
                Text(stringResource(R.string.intro), Modifier.padding(top = 4.dp, bottom = 20.dp), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge)
                PrimaryButton(stringResource(R.string.first_limit), Modifier.fillMaxWidth(), onClick = on.addLimit)
            }
            if (limits.isNotEmpty()) {
                SectionTitle(stringResource(R.string.limits))
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) { limits.forEach { l -> LimitProgress(l, s.usage) { on.openLimit(l) } } }
            }
            if (s.config.hours.isNotEmpty()) {
                SectionTitle(stringResource(R.string.blocked_hours))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    s.config.hours.forEach { h ->
                        val until = h.activeUntil(here)
                        Panel(onClick = { on.openHours(h) }) {
                            Text(h.name.ifBlank { stringResource(R.string.blocked_hours) }, style = MaterialTheme.typography.titleMedium)
                            Note(if (until != null) stringResource(R.string.on_until, atTime(until)) else stringResource(R.string.hours_range, minuteText(h.startMinute), minuteText(h.endMinute), daysText(h.days)))
                            Note(appNames(h.apps))
                        }
                    }
                }
            }
            if (s.streak > 1) Note(stringResource(R.string.streak_line, s.streak), Modifier.padding(top = 24.dp))
        }
    }
}

@Composable
private fun RowScope.TicketButton(text: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick, Modifier.offset(x = (-12).dp).heightIn(min = 48.dp)) { Text(text, color = Ink.OnStock, style = MaterialTheme.typography.labelLarge) }
}

@Composable
private fun LimitProgress(l: AppLimit, usage: Map<String, Long>, onClick: () -> Unit) {
    val cap = l.minutes * 60_000L
    if (l.shared) UsageRow(l.apps.first(), appNames(l.apps), l.usedBy("", usage), cap, onClick)
    else l.apps.forEach { app ->
        UsageRow(app, LocalAppNames.current.label(app), l.usedBy(app, usage), cap, onClick)
    }
}

@Composable
private fun UsageRow(icon: String, title: String, used: Long, cap: Long, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(icon, 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.padding(bottom = 6.dp)) {
                Text(title, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
                Text(if (used >= cap) stringResource(R.string.closed) else stringResource(R.string.used_of, durationText(used), durationText(cap)), color = if (used >= cap) Ink.Brass else Ink.Muted, style = MaterialTheme.typography.bodyMedium)
            }
            BoltLine(used.toFloat() / cap)
        }
    }
}
