package app.latch.ai

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.mockwebserver.*
import okio.Buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random

class ModelStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val server = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val body = Random(1).nextBytes(3_000_000)
    private val m = PhoneModel.SMALL
    private val hash = MessageDigest.getInstance("SHA-256").digest(body).joinToString("") { "%02x".format(it) }
    private val part get() = File(folder.root, "${m.id}.part")

    private fun store(sha: String = hash, free: Long = Long.MAX_VALUE) = ModelStore(folder.root, scope, { server.url("/model").toString() }, { body.size.toLong() }, { sha }, { free }, retryDelay = 1)
    private fun ok(from: Int = 0) = MockResponse().setResponseCode(if (from > 0) 206 else 200).setBody(Buffer().write(body, from, body.size - from))
    private fun ModelStore.settle() = runBlocking { withTimeout(10_000) { state.first { it.getValue(m).let { f -> f == Fetch.Ready || f is Fetch.Failed } }.getValue(m) } }

    @After fun stop() { scope.cancel(); server.shutdown() }

    @Test fun `downloads, checks and keeps the file`() {
        server.enqueue(ok())
        val s = store(); assertEquals(Fetch.Absent(0), s.state.value[m]); assertNull(s.file(m))
        s.start(m); assertEquals(Fetch.Ready, s.settle())
        assertArrayEquals(body, s.file(m)!!.readBytes()); assertFalse(part.exists())
        assertEquals(Fetch.Ready, store().state.value[m])
    }

    @Test fun `carries on after the connection drops`() {
        server.enqueue(ok().setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        server.dispatcher.let { queue ->
            server.dispatcher = object : Dispatcher() {
                var first = true
                override fun dispatch(request: RecordedRequest): MockResponse =
                    if (first) { first = false; queue.dispatch(request) } else ok(request.getHeader("Range")?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0)
            }
        }
        val s = store(); s.start(m); assertEquals(Fetch.Ready, s.settle())
        assertArrayEquals(body, s.file(m)!!.readBytes())
        server.takeRequest(); assertNotNull(server.takeRequest().getHeader("Range"))
    }

    @Test fun `resumes a download left from last time`() {
        part.writeBytes(body.copyOf(1_000_000)); server.enqueue(ok(1_000_000))
        val s = store(); assertEquals(Fetch.Absent(1_000_000), s.state.value[m])
        s.start(m); assertEquals(Fetch.Ready, s.settle()); assertEquals("bytes=1000000-", server.takeRequest().getHeader("Range"))
        assertArrayEquals(body, s.file(m)!!.readBytes())
    }

    @Test fun `starts over when the server ignores the resume point`() {
        part.writeBytes(ByteArray(1_000_000)); server.enqueue(ok())
        val s = store(); s.start(m); assertEquals(Fetch.Ready, s.settle()); assertArrayEquals(body, s.file(m)!!.readBytes())
    }

    @Test fun `rejects a file that isn't the one expected`() {
        server.enqueue(ok()); val s = store(sha = "0".repeat(64)); s.start(m)
        assertEquals(Fetch.Failed(Fetch.Why.DAMAGED), s.settle()); assertNull(s.file(m)); assertFalse(part.exists())
    }

    @Test fun `gives up when the server keeps refusing`() {
        repeat(6) { server.enqueue(MockResponse().setResponseCode(503)) }
        val s = store(); s.start(m); assertEquals(Fetch.Failed(Fetch.Why.CONNECTION), s.settle())
    }

    @Test fun `doesn't start without room`() {
        val s = store(free = 100_000_000); s.start(m); assertEquals(Fetch.Failed(Fetch.Why.SPACE), s.settle()); assertEquals(0, server.requestCount)
    }

    @Test fun `can be deleted`() = runBlocking {
        server.enqueue(ok()); val s = store(); s.start(m); s.settle(); s.delete(m)
        withTimeout(5_000) { s.state.first { it[m] == Fetch.Absent(0) } }; assertNull(s.file(m))
    }

    @Test fun `suggests a model by memory`() {
        assertEquals(PhoneModel.LARGE, PhoneModel.suggestedFor(5_700_000_000)); assertEquals(PhoneModel.SMALL, PhoneModel.suggestedFor(3_700_000_000)); assertNull(PhoneModel.suggestedFor(2_800_000_000))
        assertEquals(PhoneModel.SMALL, PhoneModel.of(PhoneModel.SMALL.id, 8_000_000_000)); assertEquals(PhoneModel.LARGE, PhoneModel.of("", 8_000_000_000))
    }
}
