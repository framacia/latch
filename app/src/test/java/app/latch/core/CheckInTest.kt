package app.latch.core

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class CheckInTest {
    private class Scripted(vararg val replies: Any) : Gatekeeper {
        val seen = mutableListOf<List<Turn>>()
        override suspend fun decide(context: CheckInContext, turns: List<Turn>): GateReply {
            seen += turns
            return when (val r = replies[seen.size - 1]) { is Throwable -> throw r; else -> r as GateReply }
        }
        override suspend fun chat(settings: GatekeeperSettings, turns: List<Turn>) = error("unused")
    }

    private val ctx = CheckInContext("TikTok", Reason.LimitReached("a", 30, false), GatekeeperSettings(strictness = 3), "Wed 17:41", 1, 0)
    private fun checkIn(g: Gatekeeper, strictness: Int = 3) = CheckIn(g, ctx.copy(settings = ctx.settings.copy(strictness = strictness)))

    @Test fun `asks, then offers a pass that can be renegotiated`() = runTest {
        val g = Scripted(GateReply("What for?", Decision.Ask), GateReply("Yep.", Decision.Pass(10)), GateReply("I can do 15.", Decision.Pass(15)))
        val c = checkIn(g)
        c.send("hey"); assertEquals(Outcome.Talking, c.state.value.outcome)
        c.send("a video before dinner"); assertEquals(Outcome.Offered(10), c.state.value.outcome)
        c.send("make it 25?"); assertEquals(Outcome.Offered(15), c.state.value.outcome)
        assertEquals(listOf("What do you need?", "hey", "What for?", "a video before dinner", "Yep.", "make it 25?", "I can do 15."), c.state.value.turns.map { it.text })
        assertEquals("make it 25?", g.seen.last().last().text)
    }

    @Test fun `pass length is capped by strictness whatever the model says`() = runTest {
        for ((strictness, cap) in listOf(1 to 60, 2 to 45, 3 to 30, 4 to 15, 5 to 10)) {
            val c = checkIn(Scripted(GateReply("Sure", Decision.Pass(500))), strictness)
            c.send("please"); assertEquals(Outcome.Offered(cap), c.state.value.outcome)
        }
        val c = checkIn(Scripted(GateReply("Sure", Decision.Pass(0)))); c.send("x")
        assertEquals(Outcome.Offered(1), c.state.value.outcome)
    }

    @Test fun `hold ends the conversation`() = runTest {
        val g = Scripted(GateReply("It's late.", Decision.Hold))
        val c = checkIn(g); c.send("can't sleep")
        assertEquals(Outcome.Held, c.state.value.outcome)
        c.send("please"); assertEquals(1, g.seen.size)
    }

    @Test fun `failure keeps your message, explains, and a retry sends it once`() = runTest {
        val g = Scripted(GatekeeperException(Trouble.NO_CONNECTION), GateReply("Ok", Decision.Pass(5)))
        val c = checkIn(g); c.send("need the address")
        assertEquals(Outcome.Unreachable(Trouble.NO_CONNECTION), c.state.value.outcome)
        assertFalse(c.state.value.thinking)
        c.retry()
        assertEquals(Outcome.Offered(5), c.state.value.outcome)
        assertEquals(1, g.seen.last().count { it.text == "need the address" })
    }

    @Test fun `blank messages are not sent`() = runTest {
        val g = Scripted(); checkIn(g).send("   "); assertTrue(g.seen.isEmpty())
    }

    @Test fun `prompt carries the rules and never the usage`() {
        val p = systemPrompt(ctx.copy(settings = GatekeeperSettings("Jules", Personality.BLUNT, 5, goals = "Sleep by 11", instructions = "Call me Sam")))
        for (s in listOf("Jules", "TikTok", "10 minutes", "Sleep by 11", "Call me Sam", Personality.BLUNT.voice, "30-minute", "Wed 17:41")) assertTrue("missing $s", s in p)
    }
}
