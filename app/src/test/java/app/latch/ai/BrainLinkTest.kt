package app.latch.ai

import android.app.Application
import android.content.ComponentName
import android.os.*
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.latch.core.GatekeeperException
import app.latch.core.Kind
import app.latch.core.Trouble
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/** What the app does when the model's process answers, stays silent or dies. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class BrainLinkTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val name = ComponentName(app, BrainService::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val main = shadowOf(Looper.getMainLooper())
    private val link = BrainLink(app) { PhoneModel.SMALL to File("model") }

    @After fun down() = scope.cancel()

    /** Stands in for the model. Leaves a question unanswered when [answer] is null. */
    private fun model(answer: Kind?) = shadowOf(app).setComponentNameAndServiceForBindService(name, Messenger(Handler(Looper.getMainLooper()) { m ->
        if (answer != null) m.replyTo?.send(Message.obtain(null, m.what).apply { data = Bundle().apply { putString("answer", answer.name) } })
        true
    }).binder)

    private fun ask() = scope.async { link.sort("bored") }.also { main.idle() }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun trouble(d: Deferred<Kind>) = (d.getCompletionExceptionOrNull() as? GatekeeperException)?.trouble

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun `passes on the answer`() {
        model(Kind.FUN)
        assertEquals(Kind.FUN, ask().getCompleted())
    }

    @Test fun `gives up on a model that never answers, and lets go of it`() {
        model(null)
        val asked = ask()
        main.idleFor(Duration.ofSeconds(80)); assertFalse(asked.isCompleted)
        main.idleFor(Duration.ofSeconds(15)); assertEquals(Trouble.OTHER, trouble(asked))
        assertEquals(1, shadowOf(app).unboundServiceConnections.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun `a model that dies fails at once, and the next question starts it again`() {
        model(null)
        val asked = ask()
        shadowOf(app).boundServiceConnections.single().onServiceDisconnected(name); main.idle()
        assertEquals(Trouble.OTHER, trouble(asked))
        model(Kind.TASK)
        assertEquals(Kind.TASK, ask().getCompleted())
    }
}
