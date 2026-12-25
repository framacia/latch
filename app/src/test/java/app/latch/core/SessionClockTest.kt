package app.latch.core

import org.junit.Assert.*
import org.junit.Test

class SessionClockTest {
    private fun min(n: Int) = n * 60_000L
    private val plain = Session(listOf("a"), false, 25, 1, startedAt = 0)
    private val pomo = Session(listOf("a"), true, 25, 2, startedAt = 0)

    @Test fun `plain timer runs down then is done`() {
        assertEquals(Phase.Focus(1, min(25)), phaseAt(plain, 0))
        assertEquals(Phase.Focus(1, min(1)), phaseAt(plain, min(24)))
        assertEquals(Phase.Done, phaseAt(plain, min(25)))
        assertEquals(min(25), endsAt(plain, 0))
    }

    @Test fun `pomodoro alternates and ends after the last focus round`() {
        assertEquals(Phase.Focus(1, min(5)), phaseAt(pomo, min(20)))
        assertEquals(Phase.Break(1, min(5)), phaseAt(pomo, min(25)))
        assertEquals(Phase.Focus(2, min(25)), phaseAt(pomo, min(30)))
        assertEquals(Phase.Done, phaseAt(pomo, min(55)))
        assertEquals(min(25), nextChangeAt(pomo, min(3)))
        assertEquals(min(30), nextChangeAt(pomo, min(26)))
    }

    @Test fun `pausing freezes the clock and resuming shifts the end`() {
        val paused = plain.pause(min(10))
        assertEquals(Phase.Focus(1, min(15)), phaseAt(paused, min(40)))
        assertNull(nextChangeAt(paused, min(40)))
        val resumed = paused.resume(min(40))
        assertEquals(Phase.Focus(1, min(15)), phaseAt(resumed, min(40)))
        assertEquals(min(55), endsAt(resumed, min(41)))
        assertEquals(resumed, resumed.resume(min(50)))
    }

    @Test fun `focused minutes leave out breaks and pauses`() {
        assertEquals(10, focusedMinutes(plain.pause(min(10)), min(30)))
        assertEquals(27, focusedMinutes(pomo, min(32)))
        assertEquals(50, focusedMinutes(pomo, min(500)))
    }
}
