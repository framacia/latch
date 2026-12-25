package app.latch.ai

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.*
import android.util.Log
import app.latch.core.GatekeeperException
import app.latch.core.Kind
import app.latch.core.Trouble
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

private const val OPEN = 1
private const val SORT = 2
private const val PATH = "path"
private const val EXAMPLES_AS_CHAT = "chat"
private const val TEXT = "text"
private const val ANSWER = "answer"

/** Where the runtime keeps its rearranged copy of a model, which makes opening it faster. */
fun workspace(context: Context) = File(context.cacheDir, "brain")

/**
 * Holds the on-device model in a process of its own. If the phone runs out of memory, Android takes
 * this process down and the guard carries on.
 */
class BrainService : Service() {
    private lateinit var thread: HandlerThread
    private lateinit var messenger: Messenger
    private var model: LoadedModel? = null

    override fun onCreate() {
        super.onCreate()
        thread = HandlerThread("brain").apply { start() }
        messenger = Messenger(Handler(thread.looper) { handle(it); true })
    }

    override fun onBind(intent: Intent): IBinder = messenger.binder

    private fun handle(m: Message) {
        val reply = Bundle()
        try {
            val open = model ?: LoadedModel(m.data.getString(PATH)!!, workspace(this).apply { mkdirs() }.path, m.data.getBoolean(EXAMPLES_AS_CHAT)).also { model = it }
            if (m.what == SORT) reply.putString(ANSWER, open.sort(m.data.getString(TEXT)!!).name)
        } catch (e: Exception) {
            Log.w("Latch", "The on-device model failed", e)
        } catch (e: LinkageError) {
            Log.w("Latch", "The on-device model can't run on this phone", e)
        }
        try {
            m.replyTo?.send(Message.obtain(null, m.what).apply { data = reply })
            model?.prepare()
        } catch (e: Exception) {
            Log.w("Latch", "Could not get ready for the next question", e)
        }
    }

    override fun onDestroy() {
        // Ending the process is the quickest way to give all of the memory back.
        Process.killProcess(Process.myPid())
    }
}

/** The app's side of [BrainService]. Call from the main thread. */
class BrainLink(private val context: Context, private val chosen: () -> Pair<PhoneModel, File>?) : Sorter {
    private var connection: Connection? = null

    private inner class Connection(val model: PhoneModel, val file: File) : ServiceConnection {
        val service = CompletableDeferred<Messenger>()
        private val waiting = mutableSetOf<CompletableDeferred<Kind>>()

        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val m = Messenger(binder)
            m.send(request(OPEN))
            service.complete(m)
        }
        override fun onServiceDisconnected(name: ComponentName) = lost()
        override fun onBindingDied(name: ComponentName) = lost()
        override fun onNullBinding(name: ComponentName) = lost()

        fun request(what: Int, text: String? = null): Message = Message.obtain(null, what).apply {
            data = Bundle().apply { putString(PATH, file.path); putBoolean(EXAMPLES_AS_CHAT, model.examplesAsChat); putString(TEXT, text) }
        }

        fun lost() {
            val gone = GatekeeperException(Trouble.OTHER)
            service.completeExceptionally(gone)
            waiting.toList().forEach { it.completeExceptionally(gone) }
            if (connection === this) close()
        }

        suspend fun ask(text: String): Kind {
            val answer = CompletableDeferred<Kind>()
            waiting += answer
            try {
                service.await().send(request(SORT, text).apply {
                    replyTo = Messenger(Handler(Looper.getMainLooper()) { m ->
                        val kind = m.data.getString(ANSWER)
                        if (kind != null) answer.complete(Kind.valueOf(kind)) else answer.completeExceptionally(GatekeeperException(Trouble.OTHER))
                        true
                    })
                })
                return answer.await()
            } catch (e: RemoteException) {
                throw GatekeeperException(Trouble.OTHER, e)
            } finally {
                waiting -= answer
            }
        }
    }

    /** Starts loading the model, so it is ready by the time a reason has been typed. */
    fun open(): Boolean = connect() != null

    private fun connect(): Connection? {
        val (model, file) = chosen() ?: return null
        connection?.let { if (it.file == file) return it else close() }
        return Connection(model, file).also {
            connection = it
            if (!context.bindService(Intent(context, BrainService::class.java), it, Context.BIND_AUTO_CREATE)) it.lost()
        }
    }

    fun close() {
        connection?.let(context::unbindService)
        connection = null
    }

    override suspend fun sort(text: String): Kind = withContext(Dispatchers.Main.immediate) {
        val c = connect() ?: throw GatekeeperException(Trouble.NO_MODEL)
        try {
            withTimeout(TIMEOUT_MS) { c.ask(text) }
        } catch (e: TimeoutCancellationException) {
            close()
            throw GatekeeperException(Trouble.OTHER, e)
        }
    }

    private companion object {
        const val TIMEOUT_MS = 90_000L
    }
}
