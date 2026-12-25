package app.latch.core

import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class RuleEngineTest {
    private val zone = ZoneId.of("Europe/Madrid")
    // 2026-12-23 is a Wednesday (3).
    private fun at(h: Int, m: Int = 0, day: Int = 23) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone)
    private fun ZonedDateTime.ms() = toInstant().toEpochMilli()
    private fun min(n: Int) = n * 60_000L

    private val insta = "com.instagram.android"
    private val snap = "com.snapchat.android"
    private val perApp = AppConfig(limits = listOf(AppLimit("a", listOf(insta, snap), 30)))
    private val shared = AppConfig(limits = listOf(AppLimit("a", listOf(insta, snap), 30, shared = true)))
    private val night = AppConfig(hours = listOf(BlockedHours("n", "Night", listOf(insta), 22 * 60, 7 * 60, setOf(3))))

    private fun blocked(v: Verdict) = v as Verdict.Blocked

    @Test fun `app without a rule is allowed`() =
        assertEquals(Verdict.Allowed, verdict("org.maps", at(12), perApp, LiveState(), mapOf("org.maps" to min(500))))

    @Test fun `allowed until the allowance is used, blocked from then on`() {
        assertEquals(Verdict.Allowed, verdict(insta, at(12), perApp, LiveState(), mapOf(insta to min(30) - 1)))
        assertEquals(Reason.LimitReached("a", 30, false), blocked(verdict(insta, at(12), perApp, LiveState(), mapOf(insta to min(30)))).reason)
    }

    @Test fun `per-app limit counts each app on its own, shared limit adds them up`() {
        val usage = mapOf(insta to min(20), snap to min(15))
        assertEquals(Verdict.Allowed, verdict(insta, at(12), perApp, LiveState(), usage))
        assertEquals(Reason.LimitReached("a", 30, true), blocked(verdict(insta, at(12), shared, LiveState(), usage)).reason)
    }

    @Test fun `limit only applies on its days`() {
        val weekend = AppConfig(limits = listOf(AppLimit("a", listOf(insta), 30, days = setOf(6, 7))))
        assertEquals(Verdict.Allowed, verdict(insta, at(12), weekend, LiveState(), mapOf(insta to min(90))))
        assertTrue(verdict(insta, at(12, day = 26), weekend, LiveState(), mapOf(insta to min(90))) is Verdict.Blocked)
    }

    @Test fun `overnight hours belong to the day they start`() {
        assertEquals(Verdict.Allowed, verdict(insta, at(21, 59), night, LiveState(), emptyMap()))
        val late = blocked(verdict(insta, at(22), night, LiveState(), emptyMap())).reason as Reason.Hours
        assertEquals(at(7, day = 24).ms(), late.endsAt)
        // 01:00 on Thursday is still Wednesday's block; 01:00 on Wednesday is Tuesday's, which has none.
        assertTrue(verdict(insta, at(1, day = 24), night, LiveState(), emptyMap()) is Verdict.Blocked)
        assertEquals(Verdict.Allowed, verdict(insta, at(1), night, LiveState(), emptyMap()))
        assertEquals(Verdict.Allowed, verdict(insta, at(7, day = 24), night, LiveState(), emptyMap()))
    }

    @Test fun `daytime hours`() {
        val work = AppConfig(hours = listOf(BlockedHours("w", "Work", listOf(insta), 9 * 60, 17 * 60)))
        assertTrue(verdict(insta, at(9), work, LiveState(), emptyMap()) is Verdict.Blocked)
        assertEquals(Verdict.Allowed, verdict(insta, at(17), work, LiveState(), emptyMap()))
    }

    @Test fun `focus blocks its apps while focusing but not in a break`() {
        val start = at(12).ms()
        val live = LiveState(session = Session(listOf(insta), true, 25, 2, start))
        assertTrue(blocked(verdict(insta, at(12, 10), AppConfig(), live, emptyMap())).reason is Reason.Focus)
        assertEquals(Verdict.Allowed, verdict(insta, at(12, 27), AppConfig(), live, emptyMap()))
        assertEquals(Verdict.Allowed, verdict(snap, at(12, 10), AppConfig(), live, emptyMap()))
    }

    @Test fun `a pass opens its own app only, until it ends`() {
        val now = at(12)
        val live = LiveState(passes = mapOf(insta to Pass(now.ms(), now.ms() + min(10))))
        val usage = mapOf(insta to min(40), snap to min(40))
        assertEquals(Verdict.Allowed, verdict(insta, now.plusMinutes(9), perApp, live, usage))
        assertTrue(verdict(insta, now.plusMinutes(10), perApp, live, usage) is Verdict.Blocked)
        assertTrue(verdict(snap, now, perApp, live, usage) is Verdict.Blocked)
    }

    @Test fun `emergency pass opens everything`() {
        val live = LiveState(emergencyUntil = at(13).ms(), session = Session(listOf(insta), false, 60, 1, at(12).ms()))
        assertEquals(Verdict.Allowed, verdict(insta, at(12, 30), perApp, live, mapOf(insta to min(99))))
        assertTrue(verdict(insta, at(13), perApp, live, mapOf(insta to min(99))) is Verdict.Blocked)
    }

    @Test fun `hold is reported only while it lasts and only when blocked`() {
        val live = LiveState(holds = mapOf(insta to at(12, 5).ms()))
        val over = mapOf(insta to min(40))
        assertEquals(at(12, 5).ms(), blocked(verdict(insta, at(12), perApp, live, over)).holdUntil)
        assertNull(blocked(verdict(insta, at(12, 5), perApp, live, over)).holdUntil)
        assertEquals(Verdict.Allowed, verdict(insta, at(12), perApp, live, emptyMap()))
    }

    @Test fun `phone, launcher and Latch are never blocked`() {
        val cfg = AppConfig(limits = listOf(AppLimit("a", listOf("com.dialer"), 0)))
        assertEquals(Verdict.Allowed, verdict("com.dialer", at(12), cfg, LiveState(), emptyMap(), neverBlock = setOf("com.dialer")))
    }

    @Test fun `rules that are blocking now cannot be edited, even during a pass`() {
        val limit = perApp.limits[0]
        assertFalse(isLocked(limit, at(12), mapOf(insta to min(10))))
        assertTrue(isLocked(limit, at(12), mapOf(insta to min(30))))
        assertTrue(isLocked(night.hours[0], at(23)))
        assertFalse(isLocked(night.hours[0], at(12)))
    }
}
