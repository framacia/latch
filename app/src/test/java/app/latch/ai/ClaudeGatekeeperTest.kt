package app.latch.ai

import app.latch.core.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.*
import org.junit.*
import org.junit.Assert.*

class ClaudeGatekeeperTest {
    private val server = MockWebServer()
    @Before fun up() = server.start()
    @After fun down() = server.shutdown()

    private fun gate(key: String? = "sk-test") = ClaudeGatekeeper({ key }, server.url("/").toString().trimEnd('/'), retries = 0)
    private val ctx = CheckInContext("TikTok", Reason.Focus(null), GatekeeperSettings(), "Wed 17:41", 0, 0)
    private val hi = listOf(Turn(false, "What do you need?"), Turn(true, "10 min?"))

    private fun reply(text: String, stop: String = "end_turn") = MockResponse().setHeader("content-type", "application/json").setBody(buildJsonObject {
        put("id", "msg_1"); put("type", "message"); put("role", "assistant"); put("model", "claude-opus-5-6")
        putJsonArray("content") {
            addJsonObject { put("type", "thinking"); put("thinking", ""); put("signature", "s") }
            addJsonObject { put("type", "text"); put("text", text) }
        }
        put("stop_reason", stop); put("stop_sequence", JsonNull)
        putJsonObject("usage") { put("input_tokens", 1); put("output_tokens", 1) }
    }.toString())

    private fun trouble(r: MockResponse?, key: String? = "sk-test"): Trouble {
        r?.let(server::enqueue)
        return assertThrows(GatekeeperException::class.java) { runBlocking { gate(key).decide(ctx, hi) } }.trouble
    }

    @Test fun `reads a decision and sends the chat as it happened`() = runBlocking {
        val raw = """{"reply":"Yep.","decision":"pass","minutes":10}"""
        server.enqueue(reply(raw))
        assertEquals(GateReply("Yep.", Decision.Pass(10), raw), gate().decide(ctx, hi))
        val req = server.takeRequest()
        assertEquals("Bearer sk-test", req.getHeader("Authorization"))
        assertTrue(req.path!!.startsWith("/v1/messages"))
        val body = Json.parseToJsonElement(req.body.readUtf8()).jsonObject
        assertEquals("claude-opus-5-6", body["model"]!!.jsonPrimitive.content)
        assertEquals("low", body["output_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertEquals("json_schema", body["output_config"]!!.jsonObject["format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        // The API wants the user to speak first, so the opening line goes in the system prompt instead.
        val messages = body["messages"]!!.jsonArray
        assertEquals(1, messages.size); assertEquals("user", messages[0].jsonObject["role"]!!.jsonPrimitive.content)
    }

    @Test fun `the model sees its own earlier decisions`() = runBlocking {
        val raw = """{"reply":"Yep.","decision":"pass","minutes":10}"""
        server.enqueue(reply("""{"reply":"I can do 15.","decision":"pass","minutes":15}"""))
        gate().decide(ctx, hi + Turn(false, "Yep.", raw) + Turn(true, "make it 25?"))
        val messages = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject["messages"]!!.jsonArray
        assertEquals(3, messages.size)
        assertTrue(raw.replace("\"", "\\\"") in messages[1].toString())
    }

    @Test fun `ask and hold`() = runBlocking {
        server.enqueue(reply("""{"reply":"Why?","decision":"ask","minutes":0}""")); assertEquals(Decision.Ask, gate().decide(ctx, hi).decision)
        server.enqueue(reply("""{"reply":"No.","decision":"hold","minutes":0}""")); assertEquals(Decision.Hold, gate().decide(ctx, hi).decision)
    }

    @Test fun `chat returns plain text`() = runBlocking {
        server.enqueue(reply("Tell me more.")); assertEquals("Tell me more.", gate().chat(GatekeeperSettings(), hi))
    }

    @Test fun `every failure gets a cause you can act on`() {
        fun err(code: Int, type: String) = MockResponse().setResponseCode(code).setHeader("content-type", "application/json").setBody("""{"type":"error","error":{"type":"$type","message":"m"}}""")
        assertEquals(Trouble.NO_KEY, trouble(null, key = null))
        assertEquals(Trouble.BAD_KEY, trouble(err(401, "authentication_error")))
        assertEquals(Trouble.BILLING, trouble(err(402, "billing_error")))
        assertEquals(Trouble.BUSY, trouble(err(429, "rate_limit_error")))
        assertEquals(Trouble.BUSY, trouble(err(529, "overloaded_error")))
        assertEquals(Trouble.NO_CONNECTION, trouble(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START)))
        assertEquals(Trouble.OTHER, trouble(reply("not json at all")))
        assertEquals(Trouble.OTHER, trouble(reply("""{"reply":"hm","decision":"pass","minutes":5}""", stop = "refusal")))
        assertEquals(Trouble.OTHER, trouble(reply("""{"reply":"hm","decision":"pa""", stop = "max_tokens")))
    }

    @Test fun `gives up on an answer that takes too long`() {
        server.enqueue(reply("late").setHeadersDelay(5, java.util.concurrent.TimeUnit.SECONDS))
        val slow = ClaudeGatekeeper({ "sk-test" }, server.url("/").toString().trimEnd('/'), retries = 0, patience = 1_500)
        assertEquals(Trouble.NO_CONNECTION, assertThrows(GatekeeperException::class.java) { runBlocking { slow.decide(ctx, hi) } }.trouble)
    }

    @Test fun `getting ready sends nothing`() = runBlocking {
        gate().warmUp(GatekeeperSettings()); gate(null).warmUp(GatekeeperSettings())
        assertEquals(0, server.requestCount)
    }
}
