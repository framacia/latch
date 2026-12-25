package app.latch.data

import app.latch.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class RepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private var now = LocalDate.of(2026, 12, 23).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun repo(dir: File = tmp.root) = Repository(dir) { now }
    private fun min(n: Int) = n * 60_000L

    @Test fun `everything survives a restart`() {
        repo().apply {
            saveLimit(AppLimit("1", listOf("a"), 30)); startPass("a", 10); startHold("b"); updateGatekeeper { it.copy(name = "Jules") }
        }
        val r = repo()
        assertEquals("Jules", r.config.value.gatekeeper.name)
        assertEquals(30, r.config.value.limits.single().minutes)
        assertEquals(now + min(10), r.live.value.passes["a"]!!.endsAt)
        assertEquals(now + HOLD_MS, r.live.value.holds["b"])
        assertEquals(listOf(LogKind.PASS, LogKind.HOLD), r.history.value.log.map { it.kind })
        assertEquals("2026-12-23", r.history.value.since)
    }

    @Test fun `a damaged file is set aside, not fatal`() {
        File(tmp.root, "config.json").writeText("""{"limits":[{"id":"1","ap""")
        assertEquals(AppConfig(), repo().config.value)
        assertTrue(File(tmp.root, "config.json.bad").readText().startsWith("""{"limits"""))
    }

    @Test fun `saving a limit again replaces it, deleting removes it`() {
        val r = repo()
        r.saveLimit(AppLimit("1", listOf("a"), 30)); r.saveLimit(AppLimit("1", listOf("a"), 45))
        assertEquals(45, r.config.value.limits.single().minutes)
        r.deleteLimit("1"); assertTrue(r.config.value.limits.isEmpty())
    }

    @Test fun `recorded use never goes backwards and tiny visits are dropped from past days`() {
        val r = repo(); val d = LocalDate.of(2026, 12, 23); val y = d.minusDays(1)
        r.recordUsage(mapOf(d to mapOf("a" to min(10)), y to mapOf("a" to min(50), "b" to 900L)))
        r.recordUsage(mapOf(d to mapOf("a" to min(12)), y to mapOf("a" to min(3))))
        assertEquals(min(12), r.history.value.usage["2026-12-23"]!!["a"])
        assertEquals(mapOf("a" to min(50)), r.history.value.usage["2026-12-22"])
    }

    @Test fun `a finished session is logged once`() {
        val r = repo(); r.updateFocus { it.copy(apps = listOf("a"), minutes = 25) }; r.startSession()
        assertNull(r.finishSessionIfDone())
        now += min(26)
        assertNotNull(r.finishSessionIfDone()); assertNull(r.finishSessionIfDone())
        assertEquals(LogEntry(now, LogKind.SESSION, minutes = 25), r.history.value.log.single())
    }

    @Test fun `ending early logs the time that was focused`() {
        val r = repo(); r.updateFocus { it.copy(apps = listOf("a")) }; r.startSession(); now += min(8); r.pauseSession(); now += min(30); r.endSession()
        assertNull(r.live.value.session); assertEquals(8, r.history.value.log.single().minutes)
    }

    @Test fun `emergency pass is logged and can be ended`() {
        val r = repo(); r.startEmergency(30); assertEquals(now + min(30), r.live.value.emergencyUntil)
        r.endEmergency(); assertEquals(0, r.live.value.emergencyUntil); assertEquals(LogKind.EMERGENCY, r.history.value.log.single().kind)
    }

    @Test fun `counts passes and holds for one app today`() {
        val r = repo(); r.startPass("a", 5); r.startPass("b", 5); r.startHold("a"); now += 24 * min(60); r.startPass("a", 5)
        assertEquals(1, r.countToday("a", LogKind.PASS)); assertEquals(0, r.countToday("a", LogKind.HOLD))
    }
}
