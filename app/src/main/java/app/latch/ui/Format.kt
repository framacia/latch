package app.latch.ui

import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.latch.R
import app.latch.core.EVERY_DAY
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

// Dates, times and lengths, written the way the phone's language writes them.

/** A time of day, 12- or 24-hour like the rest of the phone. */
fun Context.timeText(ms: Long): String = DateFormat.getTimeFormat(this).format(Date(ms))

/** The same with an article where the language needs one: "until 22:00", "hasta las 22:00", "hasta la 1:00". */
fun Context.atTime(ms: Long): String {
    val hour = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).hour
    val one = if (DateFormat.is24HourFormat(this)) hour == 1 else hour % 12 == 1
    return getString(if (one) R.string.time_one else R.string.time_other, timeText(ms))
}

@Composable
fun atTime(ms: Long): String = LocalContext.current.atTime(ms)

@Composable
fun minuteText(minuteOfDay: Int): String {
    val t = LocalTime.of(minuteOfDay / 60 % 24, minuteOfDay % 60)
    return LocalContext.current.timeText(LocalDate.now().atTime(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
}

/** [parts] says what to show, such as "dMMM"; the order and punctuation come from the language. */
fun dayText(date: LocalDate, parts: String = "EEEEdMMMM"): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), parts)).format(date)

/** "2h 41m", or "2 h 41 min" in Spanish, which wants the spaces. */
fun durationText(ms: Long): String {
    val width = if (Locale.getDefault().language == "es") MeasureFormat.FormatWidth.SHORT else MeasureFormat.FormatWidth.NARROW
    val minutes = (ms / 60_000).toInt()
    val hours = minutes / 60 * 60
    return listOf(hours, minutes - hours).filter { it > 0 }.ifEmpty { listOf(0) }.joinToString(" ") { lengthText(it, width) }
}

/** "30 minutes", "1 hour", "1 hr, 30 min" */
fun minutesText(minutes: Int): String =
    lengthText(minutes, if (minutes < 60 || minutes % 60 == 0) MeasureFormat.FormatWidth.WIDE else MeasureFormat.FormatWidth.SHORT)

private fun lengthText(minutes: Int, width: MeasureFormat.FormatWidth): String {
    val parts = buildList {
        if (minutes >= 60) add(Measure(minutes / 60, MeasureUnit.HOUR))
        if (minutes % 60 > 0 || minutes == 0) add(Measure(minutes % 60, MeasureUnit.MINUTE))
    }
    return MeasureFormat.getInstance(Locale.getDefault(), width).formatMeasures(*parts.toTypedArray())
}

@Composable
fun daysText(days: Set<Int>): String = when (days) {
    EVERY_DAY -> stringResource(R.string.every_day)
    setOf(1, 2, 3, 4, 5) -> stringResource(R.string.weekdays)
    setOf(6, 7) -> stringResource(R.string.weekends)
    else -> days.sorted().joinToString(", ") { DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
}

/** "8 seconds" */
fun secondsText(seconds: Int): String =
    MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.WIDE).format(Measure(seconds, MeasureUnit.SECOND))
