package app.latch.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.latch.core.describeDays
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

/** A time of day the way this phone shows it, 12- or 24-hour. */
fun Context.timeText(ms: Long): String = DateFormat.getTimeFormat(this).format(Date(ms))

@Composable
fun timeText(ms: Long): String = LocalContext.current.timeText(ms)

@Composable
fun minuteText(minuteOfDay: Int): String {
    val t = LocalTime.of(minuteOfDay / 60 % 24, minuteOfDay % 60)
    return timeText(LocalDate.now().atTime(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
}

fun dayText(date: LocalDate, pattern: String = "EEEE d MMMM"): String = DateTimeFormatter.ofPattern(pattern).format(date)

fun minutesText(minutes: Int): String = when {
    minutes == 1 -> "1 minute"
    minutes < 60 -> "$minutes minutes"
    minutes == 60 -> "1 hour"
    minutes % 60 == 0 -> "${minutes / 60} hours"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/** Days as part of a sentence: "every day", but "Mon, Wed" keeps its capitals. */
fun daysText(days: Set<Int>): String = days.describeDays().let { if (it.startsWith("Every") || it.startsWith("Week")) it.replaceFirstChar(Char::lowercase) else it }
