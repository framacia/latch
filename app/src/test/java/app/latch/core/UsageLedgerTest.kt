package app.latch.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class UsageLedgerTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val today = LocalDate.of(2026, 12, 23)
    private fun t(h: Int, m: Int, day: LocalDate = today) = LocalDateTime.of(day, java.time.LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()
    private fun min(n: Int) = n * 60_000L
    private fun ledger(vararg e: UsageEvent) = UsageLedger(zone).apply { e.forEach(::accept) }
    private fun r(at: Long, p: String = "a", c: String = "Main") = UsageEvent(at, p, c, EventKind.RESUMED)
    private fun p(at: Long, p: String = "a", c: String = "Main") = UsageEvent(at, p, c, EventKind.PAUSED)
    private fun s(at: Long, p: String = "a", c: String = "Main") = UsageEvent(at, p, c, EventKind.STOPPED)
    private fun off(at: Long) = UsageEvent(at, "android", "", EventKind.SCREEN_OFF)

    @Test fun `counts closed and still-open time`() {
        val l = ledger(r(t(9, 0)), p(t(9, 10)), r(t(10, 0)))
        assertEquals(mapOf("a" to min(15)), l.usageOn(today, t(10, 5)))
        assertEquals(setOf("a"), l.foreground())
    }

    @Test fun `another screen of the same class keeps counting when the first one stops`() {
        val l = ledger(r(t(9, 0)), p(t(9, 1)), r(t(9, 1)), s(t(9, 2)))
        assertEquals(setOf("a"), l.foreground())
        assertEquals(mapOf("a" to min(20)), l.usageOn(today, t(9, 20)))
    }

    @Test fun `app that dies without pausing is closed by its stop event`() {
        val l = ledger(r(t(9, 0)), s(t(9, 5)))
        assertTrue(l.foreground().isEmpty())
        assertEquals(mapOf("a" to min(5)), l.usageOn(today, t(12, 0)))
    }

    @Test fun `screen off closes everything`() {
        val l = ledger(r(t(9, 0)), off(t(9, 5)))
        assertTrue(l.foreground().isEmpty())
        assertEquals(mapOf("a" to min(5)), l.usageOn(today, t(12, 0)))
    }

    @Test fun `split screen counts both apps`() {
        val l = ledger(r(t(9, 0)), r(t(9, 0), "b"), p(t(9, 10)), p(t(9, 30), "b"))
        assertEquals(mapOf("a" to min(10), "b" to min(30)), l.usageOn(today, t(12, 0)))
    }

    @Test fun `use across midnight is split between the days`() {
        val y = today.minusDays(1)
        val l = ledger(r(t(23, 50, y)), p(t(0, 20)))
        assertEquals(mapOf("a" to min(10)), l.usageOn(y, t(12, 0)))
        assertEquals(mapOf("a" to min(20)), l.usageOn(today, t(12, 0)))
        val open = ledger(r(t(23, 50, y)))
        assertEquals(mapOf("a" to min(5)), open.usageOn(today, t(0, 5)))
    }

    @Test fun `pause without a resume is ignored`() =
        assertEquals(emptyMap<String, Long>(), ledger(p(t(9, 0))).usageOn(today, t(10, 0)))

    @Test fun `repeated events from overlapping reads are dropped`() {
        val w = EventWindow()
        val first = listOf(r(10_000), p(11_000))
        assertEquals(first, w.fresh(first))
        assertEquals(listOf(r(11_500)), w.fresh(first + r(11_500)))
        assertEquals(11_500L - EventWindow.OVERLAP_MS, w.readFrom)
    }
}
