package app.latch.ai

import app.latch.core.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class PhoneGatekeeperTest {
    private val heard = mutableListOf<String>()
    private fun keeper(kind: Kind) = PhoneGatekeeper({ heard += it; kind }, { p, k -> "$p $k" })
    private fun context(strictness: Int = 3, passes: Int = 0) = CheckInContext("TikTok", Reason.LimitReached("a", 30, false), GatekeeperSettings(personality = Personality.WITTY, strictness = strictness), "", passes, 0)
    private fun said(vararg s: String) = listOf(Turn(false, "What do you need?")) + s.map { Turn(true, it) }

    @Test fun `a task opens the app for the time asked`() = runTest {
        assertEquals(GateReply("WITTY PASS", Decision.Pass(15)), keeper(Kind.TASK).decide(context(), said("fix my sink, 15 min")))
    }
    @Test fun `an answer is read together with what came before`() = runTest {
        keeper(Kind.TASK).decide(context(), listOf(Turn(true, "open it"), Turn(false, "What for?"), Turn(true, "to answer my sister")))
        assertEquals(listOf("open it. to answer my sister"), heard)
    }
    @Test fun `boredom is refused in character`() = runTest { assertEquals(GateReply("WITTY HOLD", Decision.Hold), keeper(Kind.FUN).decide(context(), said("bored"))) }
    @Test fun `a rationed task says so`() = runTest { assertEquals(GateReply("WITTY SPENT", Decision.Hold), keeper(Kind.TASK).decide(context(5, passes = 1), said("reply to Ana"))) }
    @Test fun `an emergency never waits for the model`() = runTest {
        assertEquals(GateReply("WITTY URGENT", Decision.Pass(30)), keeper(Kind.FUN).decide(context(), said("Mi papá está en el hospital"))); assertTrue(heard.isEmpty())
    }
    @Test fun `no reason gets a question`() = runTest { assertEquals(GateReply("WITTY ASK", Decision.Ask), keeper(Kind.UNCLEAR).decide(context(), said("pls"))) }
}
