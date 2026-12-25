package app.latch.ui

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
        Text(dayText(here.toLocalDate()), Modifier.padding(horizontal = Side).padding(top = 20.dp), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium)

        val used = allowanceUsed(s.config, s.usage, here.dayOfWeek.value)
        if (used != null) {
            val left = limits.sumOf { l ->
                val cap = l.minutes * 60_000L
                if (l.shared) (cap - l.usedBy("", s.usage)).coerceAtLeast(0) else l.apps.sumOf { (cap - l.usedBy(it, s.usage)).coerceAtLeast(0) }
            }
            Text(
                if (left < 60_000) "Bolted for today" else "${formatDuration(left)} left",
                Modifier.padding(horizontal = Side).padding(top = 2.dp).semantics { heading() }, style = MaterialTheme.typography.displayMedium,
            )
            Bolt(used, "${(used * 100).toInt()} percent of today's allowance used", Modifier.padding(top = 12.dp), height = 104.dp)
        } else {
            Text(if (s.config.hours.isEmpty()) "Nothing is bolted" else "No limits today", Modifier.padding(horizontal = Side).padding(top = 2.dp).semantics { heading() }, style = MaterialTheme.typography.displayMedium)
            Bolt(0f, "Bolt drawn back", Modifier.padding(top = 12.dp), height = 104.dp)
        }

        Column(Modifier.padding(horizontal = Side).padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!s.canGuard) Panel(onClick = on.fixPermissions) {
                Text("Latch can't block anything yet", color = Ink.Brick, style = MaterialTheme.typography.titleMedium)
                Note("A permission is missing. Tap to fix it.")
            }
            if (s.live.emergencyUntil > now) Ticket(
                kind = "EMERGENCY PASS", kindColor = Ink.BrickDeep, title = formatClock(s.live.emergencyUntil - now), detail = "Every app is open until ${timeText(s.live.emergencyUntil)}",
                footer = { TicketButton("Close everything again", on.endEmergency) },
            )
            s.live.passes.filterValues { it.endsAt > now }.forEach { (app, pass) ->
                Ticket(kind = "PASS", corner = names.label(app), title = formatClock(pass.endsAt - now), detail = "Open until ${timeText(pass.endsAt)}", footer = { TicketButton("I'm done early") { on.endPass(app) } })
            }
            s.live.holds.filterValues { it > now }.forEach { (app, until) ->
                Ticket(kind = "HOLD", kindColor = Ink.BrickDeep, corner = names.label(app), title = formatClock(until - now), detail = "Then you can check in again")
            }
            s.live.session?.let { session ->
                Panel(onClick = on.openFocus) {
                    Text("Focus session", style = MaterialTheme.typography.titleMedium)
                    Note(when (val p = phaseAt(session, now)) {
                        is Phase.Focus -> if (session.pausedAt != null) "On pause" else "${formatClock(p.leftMs)} left"
                        is Phase.Break -> "On a break, ${formatClock(p.leftMs)} left"
                        Phase.Done -> "Finished"
                    })
                }
            }
        }

        Column(Modifier.padding(horizontal = Side)) {
            if (limits.isEmpty() && s.config.hours.isEmpty()) {
                Text("Pick an app that eats your time and give it a daily limit. When the time is up, the bolt slides shut.", Modifier.padding(top = 4.dp, bottom = 20.dp), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge)
                PrimaryButton("Set your first limit", Modifier.fillMaxWidth(), onClick = on.addLimit)
            }
            if (limits.isNotEmpty()) {
                SectionTitle("Limits")
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) { limits.forEach { l -> LimitProgress(l, s.usage) { on.openLimit(l) } } }
            }
            if (s.config.hours.isNotEmpty()) {
                SectionTitle("Blocked hours")
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    s.config.hours.forEach { h ->
                        val until = h.activeUntil(here)
                        Panel(onClick = { on.openHours(h) }) {
                            Text(h.name.ifBlank { "Blocked hours" }, style = MaterialTheme.typography.titleMedium)
                            Note(if (until != null) "On until ${timeText(until)}" else "${minuteText(h.startMinute)} to ${minuteText(h.endMinute)}, ${daysText(h.days)}")
                            Note(appNames(h.apps))
                        }
                    }
                }
            }
            if (s.streak > 1) Note("${s.streak} days in a row without going past a limit.", Modifier.padding(top = 24.dp))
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
                Text(if (used >= cap) "Closed" else "${formatDuration(used)} of ${formatDuration(cap)}", color = if (used >= cap) Ink.Brass else Ink.Muted, style = MaterialTheme.typography.bodyMedium)
            }
            BoltLine(used.toFloat() / cap)
        }
    }
}
