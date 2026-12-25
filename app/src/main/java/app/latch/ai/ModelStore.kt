package app.latch.ai

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface Fetch {
    /** Not on the phone. [done] bytes may be left from an earlier attempt. */
    data class Absent(val done: Long = 0) : Fetch
    data class Loading(val done: Long) : Fetch
    data object Checking : Fetch
    data object Ready : Fetch
    data class Failed(val why: Why) : Fetch
    enum class Why { CONNECTION, SPACE, DAMAGED }
}

/** Downloads models and keeps them. Interrupted downloads carry on where they stopped. */
class ModelStore(
    private val dir: File,
    private val scope: CoroutineScope,
    private val urlOf: (PhoneModel) -> String = { it.url },
    private val sizeOf: (PhoneModel) -> Long = { it.bytes },
    private val hashOf: (PhoneModel) -> String = { it.sha256 },
    private val freeSpace: () -> Long = { dir.apply { mkdirs() }.usableSpace },
    private val retryDelay: Long = 3_000,
) {
    private val jobs = mutableMapOf<PhoneModel, Job>()
    private val _state = MutableStateFlow(PhoneModel.entries.associateWith(::onDisk))
    val state: StateFlow<Map<PhoneModel, Fetch>> = _state.asStateFlow()

    private fun whole(m: PhoneModel) = File(dir, "${m.id}.litertlm")
    private fun part(m: PhoneModel) = File(dir, "${m.id}.part")

    /** The finished file, or null. */
    fun file(m: PhoneModel): File? = whole(m).takeIf { it.length() == sizeOf(m) }

    private fun onDisk(m: PhoneModel): Fetch = if (file(m) != null) Fetch.Ready else Fetch.Absent(part(m).length())
    private fun set(m: PhoneModel, f: Fetch) = _state.update { it + (m to f) }

    @Synchronized
    fun start(m: PhoneModel) {
        if (jobs[m]?.isActive == true || file(m) != null) return
        set(m, Fetch.Loading(part(m).length()))
        jobs[m] = scope.launch(Dispatchers.IO) {
            try {
                set(m, download(m))
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                set(m, Fetch.Failed(if (freeSpace() < MARGIN) Fetch.Why.SPACE else Fetch.Why.CONNECTION))
            }
        }
    }

    @Synchronized
    fun stop(m: PhoneModel) {
        val job = jobs.remove(m) ?: return
        scope.launch { job.cancelAndJoin(); set(m, onDisk(m)) }
    }

    @Synchronized
    fun delete(m: PhoneModel) {
        val job = jobs.remove(m)
        scope.launch(Dispatchers.IO) { job?.cancelAndJoin(); whole(m).delete(); part(m).delete(); set(m, onDisk(m)) }
    }

    private suspend fun download(m: PhoneModel): Fetch {
        dir.mkdirs()
        if (part(m).length() > sizeOf(m)) part(m).delete()
        if (freeSpace() < sizeOf(m) - part(m).length() + m.workspace + MARGIN) return Fetch.Failed(Fetch.Why.SPACE)
        var failures = 0
        while (part(m).length() < sizeOf(m)) {
            val before = part(m).length()
            try {
                pull(m)
            } catch (e: IOException) {
                if (part(m).length() > before) failures = 0
                if (++failures > RETRIES || freeSpace() < MARGIN) throw e
                delay(retryDelay * failures)
            }
        }
        set(m, Fetch.Checking)
        if (part(m).length() != sizeOf(m) || sha256(part(m)) != hashOf(m)) {
            part(m).delete()
            return Fetch.Failed(Fetch.Why.DAMAGED)
        }
        if (!part(m).renameTo(whole(m))) throw IOException("can't keep the finished file")
        return Fetch.Ready
    }

    private suspend fun pull(m: PhoneModel) {
        val from = part(m).length()
        val http = URL(urlOf(m)).openConnection() as HttpURLConnection
        try {
            http.connectTimeout = 20_000
            http.readTimeout = 30_000
            if (from > 0) http.setRequestProperty("Range", "bytes=$from-")
            val resumed = when (val code = http.responseCode) {
                HttpURLConnection.HTTP_PARTIAL -> true
                HttpURLConnection.HTTP_OK -> false
                else -> throw IOException("server said $code")
            }
            var done = if (resumed) from else 0L
            var shown = 0L
            http.inputStream.use { input ->
                FileOutputStream(part(m), resumed).use { out ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        if (done > sizeOf(m)) return
                        if (done - shown > 1_000_000) { shown = done; set(m, Fetch.Loading(done)) }
                    }
                }
            }
            if (done < sizeOf(m)) throw IOException("stopped at $done")
        } finally {
            http.disconnect()
        }
    }

    private suspend fun sha256(f: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val RETRIES = 5
        const val MARGIN = 200_000_000L
    }
}
