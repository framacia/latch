package app.latch.ui

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import app.latch.R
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
        ScreenTitle(stringResource(R.string.insights))
        Choice(listOf(7 to stringResource(R.string.week), 30 to stringResource(R.string.month)), span) { span = it; back = 0; picked = null }

        val day = s.days.firstOrNull { it.date == picked }
        Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Note(day?.let { dayText(it.date) } ?: stringResource(R.string.average))
                Text(durationText(day?.totalMs ?: s.averageMs), style = MaterialTheme.typography.displayMedium)
            }
        }
        val change = s.changePerDayMs
        Note(when {
            day != null -> stringResource(R.string.tap_day_again)
            s.totalMs == 0L -> stringResource(R.string.no_use)
            change == null -> stringResource(R.string.no_compare)
            abs(change) < 60_000 -> stringResource(if (span == 7) R.string.same_week else R.string.same_month)
            change < 0 -> stringResource(if (span == 7) R.string.less_week else R.string.less_month, durationText(abs(change)))
            else -> stringResource(if (span == 7) R.string.more_week else R.string.more_month, durationText(abs(change)))
        })

        DayBars(s.days, picked) { picked = if (picked == it) null else it }

        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            QuietButton(stringResource(R.string.earlier), Modifier.offset(x = (-12).dp), color = if (hasOlder) Ink.Lichen else Ink.Fern) { if (hasOlder) { back++; picked = null } }
            Note(stringResource(R.string.date_range, dayText(s.days.first().date, "dMMM"), dayText(s.days.last().date, "dMMM")))
            QuietButton(stringResource(R.string.later), Modifier.offset(x = 12.dp), color = if (back > 0) Ink.Lichen else Ink.Fern) { if (back > 0) { back--; picked = null } }
        }

        val apps = (day?.apps?.toList()?.sortedByDescending { it.second } ?: s.topApps).filter { it.second >= 60_000 }.take(8)
        if (apps.isNotEmpty()) {
            SectionTitle(stringResource(R.string.most_used))
            val most = apps.first().second
            apps.forEach { (app, ms) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Row(Modifier.padding(bottom = 5.dp)) {
                            Text(LocalAppNames.current.label(app), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text(durationText(ms), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge)
                        }
                        Box(Modifier.fillMaxWidth(ms.toFloat() / most).height(6.dp).clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)).background(Ink.Lichen))
                    }
                }
            }
        }

        SectionTitle(stringResource(R.string.at_the_door))
        val focused = s.log.filter { it.kind == LogKind.SESSION }.sumOf { it.minutes }
        listOf(
            stringResource(R.string.check_ins) to "${s.count(LogKind.CHECK_IN)}",
            stringResource(R.string.passes_used) to "${s.count(LogKind.PASS)}",
            stringResource(R.string.holds) to "${s.count(LogKind.HOLD)}",
            stringResource(R.string.emergency_passes) to "${s.count(LogKind.EMERGENCY)}",
            stringResource(R.string.time_in_focus) to durationText(focused * 60_000L),
            stringResource(R.string.streak) to pluralStringResource(R.plurals.day_count, streak, streak),
        ).forEach { (label, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
                Text(label, Modifier.weight(1f), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge)
                Text(value, style = MaterialTheme.typography.titleMedium)
            }
        }
        Note(stringResource(R.string.streak_note), Modifier.padding(top = 16.dp))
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
                            .semantics { contentDescription = "${dayText(d.date)}, ${durationText(d.totalMs)}" }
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
