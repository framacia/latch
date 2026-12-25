package app.latch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.latch.core.*
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

@Composable
fun InsightsScreen(history: History, usageToday: Map<String, Long>, today: LocalDate, streak: Int) {
    var span by remember { mutableIntStateOf(7) }
    var back by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    // Today's saved figure lags by up to a minute; show the live one.
    val h = remember(history, usageToday) { history.copy(usage = history.usage + (today.toString() to usageToday)) }
    val end = today.minusDays(back.toLong() * span)
    val s = remember(h, end, span) { summarise(h, end, span, ZoneId.systemDefault()) }
    val hasOlder = h.usage.keys.minOrNull()?.let { it < s.days.first().date.toString() } == true

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Side).padding(bottom = 24.dp)) {
        ScreenTitle("Insights")
        Choice(listOf(7 to "Week", 30 to "Month"), span) { span = it; back = 0; picked = null }

        val day = s.days.firstOrNull { it.date == picked }
        Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Note(day?.let { dayText(it.date) } ?: "Average per day")
                Text(formatDuration(day?.totalMs ?: s.averageMs), style = MaterialTheme.typography.displayMedium)
            }
        }
        val change = s.changePerDayMs
        Note(when {
            day != null -> "Tap the day again to see the average"
            s.totalMs == 0L -> "No use recorded in these days"
            change == null -> "Nothing earlier to compare with yet"
            abs(change) < 60_000 -> "Same as the ${if (span == 7) "week" else "month"} before"
            else -> "${formatDuration(abs(change))} ${if (change < 0) "less" else "more"} a day than the ${if (span == 7) "week" else "month"} before"
        })

        DayBars(s.days, picked) { picked = if (picked == it) null else it }

        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            QuietButton("Earlier", Modifier.offset(x = (-12).dp), color = if (hasOlder) Ink.Lichen else Ink.Fern) { if (hasOlder) { back++; picked = null } }
            Note("${dayText(s.days.first().date, "d MMM")} to ${dayText(s.days.last().date, "d MMM")}")
            QuietButton("Later", Modifier.offset(x = 12.dp), color = if (back > 0) Ink.Lichen else Ink.Fern) { if (back > 0) { back--; picked = null } }
        }

        val apps = (day?.apps?.toList()?.sortedByDescending { it.second } ?: s.topApps).filter { it.second >= 60_000 }.take(8)
        if (apps.isNotEmpty()) {
            SectionTitle("Most used")
            val most = apps.first().second
            apps.forEach { (app, ms) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Row(Modifier.padding(bottom = 5.dp)) {
                            Text(LocalAppNames.current.label(app), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text(formatDuration(ms), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge)
                        }
                        Box(Modifier.fillMaxWidth(ms.toFloat() / most).height(6.dp).clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)).background(Ink.Lichen))
                    }
                }
            }
        }

        SectionTitle("At the door")
        val focused = s.log.filter { it.kind == LogKind.SESSION }.sumOf { it.minutes }
        listOf(
            "Check-ins" to "${s.count(LogKind.CHECK_IN)}",
            "Passes used" to "${s.count(LogKind.PASS)}",
            "Holds" to "${s.count(LogKind.HOLD)}",
            "Emergency Passes" to "${s.count(LogKind.EMERGENCY)}",
            "Time in focus" to formatDuration(focused * 60_000L),
            "Streak" to if (streak == 1) "1 day" else "$streak days",
        ).forEach { (label, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
                Text(label, Modifier.weight(1f), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge)
                Text(value, style = MaterialTheme.typography.titleMedium)
            }
        }
        Note("Your streak counts days in a row without a Pass. All of this stays on your phone.", Modifier.padding(top = 16.dp))
    }
}

/** Hours per day. One series, so one colour; tap a day to read it. */
@Composable
private fun DayBars(days: List<DayTotal>, picked: LocalDate?, onPick: (LocalDate) -> Unit) {
    val most = days.maxOf { it.totalMs }
    val stepH = when { most > 8 * 3_600_000L -> 4; most > 4 * 3_600_000L -> 2; else -> 1 }
    val top = ((most / (stepH * 3_600_000L)) + 1) * stepH * 3_600_000L
    val lines = (1..(top / (stepH * 3_600_000L)).toInt()).toList()
    val week = days.size <= 7
    Column(Modifier.padding(top = 20.dp)) {
        Row(Modifier.fillMaxWidth().height(170.dp)) {
            Row(
                Modifier.weight(1f).fillMaxHeight().drawBehind {
                    lines.forEach { i ->
                        val y = size.height * (1 - i.toFloat() * stepH * 3_600_000L / top)
                        drawLine(Ink.Fern, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
                    }
                    drawLine(Ink.Muted, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                },
            ) {
                days.forEach { d ->
                    val on = picked == null || picked == d.date
                    Box(
                        Modifier.weight(1f).fillMaxHeight().selectable(picked == d.date, role = Role.Button) { onPick(d.date) }
                            .semantics { contentDescription = "${dayText(d.date)}, ${formatDuration(d.totalMs)}" }
                            .padding(horizontal = if (week) 7.dp else 1.dp),
                        Alignment.BottomCenter,
                    ) {
                        val f = d.totalMs.toFloat() / top
                        if (f > 0) Box(Modifier.widthIn(max = 24.dp).fillMaxWidth().fillMaxHeight(f).clip(RoundedCornerShape(topStart = if (week) 4.dp else 2.dp, topEnd = if (week) 4.dp else 2.dp)).background(if (on) Ink.Lichen else Ink.Fern))
                    }
                }
            }
            Box(Modifier.width(34.dp).fillMaxHeight()) {
                lines.forEach { i ->
                    Text("${i * stepH}h", Modifier.align(Alignment.TopEnd).offset(y = 170.dp * (1 - i.toFloat() * stepH * 3_600_000L / top) - if (i == lines.last()) 0.dp else 9.dp), color = Ink.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 34.dp)) {
            days.forEachIndexed { i, d ->
                val show = week || (days.size - 1 - i) % 7 == 0
                Box(Modifier.weight(1f), Alignment.Center) {
                    if (show) Text(if (week) dayText(d.date, "EEE") else "${d.date.dayOfMonth}", Modifier.wrapContentWidth(unbounded = true), color = if (picked == d.date) Ink.Text else Ink.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, softWrap = false)
                }
            }
        }
    }
}
