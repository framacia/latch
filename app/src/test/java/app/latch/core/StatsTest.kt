package app.latch.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StatsTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val today = LocalDate.of(2026, 12, 23)
    private fun noon(d: LocalDate) = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private fun min(n: Int) = n * 60_000L

    @Test fun `streak counts today back to the first rule or last pass`() {
        assertEquals(0, streak(History(), today, zone))
        assertEquals(1, streak(History(since = "2026-12-23"), today, zone))
        assertEquals(5, streak(History(since = "2026-12-19"), today, zone))
        val h = History(since = "2026-12-01", log = listOf(LogEntry(noon(today.minusDays(3)), LogKind.PASS, "a", 10), LogEntry(noon(today), LogKind.HOLD, "a")))
        assertEquals(3, streak(h, today, zone))
    }

    @Test fun `a pass or emergency today resets the streak`() {
        for (k in listOf(LogKind.PASS, LogKind.EMERGENCY))
            assertEquals(0, streak(History(since = "2026-12-01", log = listOf(LogEntry(noon(today), k))), today, zone))
    }

    @Test fun `summary covers the range, fills empty days and compares with the one before`() {
        val h = History(
            usage = mapOf("2026-12-23" to mapOf("a" to min(60), "b" to min(30)), "2026-12-21" to mapOf("a" to min(50)), "2026-12-15" to mapOf("a" to min(280))),
            log = listOf(LogEntry(noon(today), LogKind.CHECK_IN, "a"), LogEntry(noon(today), LogKind.PASS, "a", 10), LogEntry(noon(today.minusDays(9)), LogKind.HOLD, "a")),
        )
        val s = summarise(h, today, days = 7, zone = zone)
        assertEquals(7, s.days.size)
        assertEquals(today.minusDays(6), s.days.first().date)
        assertEquals(min(140), s.totalMs)
        // Days with nothing recorded are missing data, not zero use.
        assertEquals(min(70), s.averageMs)
        assertEquals(listOf("a" to min(110), "b" to min(30)), s.topApps)
        assertEquals(min(70) - min(280), s.changePerDayMs)
        assertEquals(1, s.count(LogKind.PASS)); assertEquals(0, s.count(LogKind.HOLD))
    }

    @Test fun `no comparison without earlier data`() =
        assertNull(summarise(History(usage = mapOf("2026-12-23" to mapOf("a" to 1L))), today, 7, zone).changePerDayMs)

    @Test fun `allowance used today is the share of every limit that applies`() {
        val cfg = AppConfig(limits = listOf(AppLimit("1", listOf("a", "b"), 30), AppLimit("2", listOf("c", "d"), 60, shared = true), AppLimit("3", listOf("e"), 60, days = setOf(6))))
        // a 30/30 (capped), b 15/30, c+d 30/60 -> 75 of 120
        assertEquals(0.625f, allowanceUsed(cfg, mapOf("a" to min(90), "b" to min(15), "c" to min(30), "e" to min(60)), 3)!!, 0.001f)
        assertNull(allowanceUsed(AppConfig(), emptyMap(), 3))
    }

    @Test fun `durations read naturally`() {
        assertEquals("0m", formatDuration(20_000)); assertEquals("45m", formatDuration(min(45)))
        assertEquals("2h", formatDuration(min(120))); assertEquals("2h 10m", formatDuration(min(130)))
        assertEquals("4:59", formatClock(299_000)); assertEquals("1:05:00", formatClock(min(65))); assertEquals("0:01", formatClock(1))
    }
}
