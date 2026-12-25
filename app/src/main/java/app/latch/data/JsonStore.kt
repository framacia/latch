package app.latch.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

/** One value kept in memory and mirrored to a JSON file. */
class JsonStore<T>(private val file: File, private val serializer: KSerializer<T>, default: T) {
    private val _state = MutableStateFlow(load(default))
    val state: StateFlow<T> = _state.asStateFlow()

    @Synchronized
    fun update(change: (T) -> T): T {
        val next = change(_state.value)
        if (next != _state.value) {
            _state.value = next
            // Write beside the file, then swap, so a crash can't leave half of it.
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.encodeToString(serializer, next))
            Files.move(tmp.toPath(), file.toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
        }
        return next
    }

    private fun load(default: T): T {
        if (!file.exists()) return default
        return try {
            json.decodeFromString(serializer, file.readText())
        } catch (e: SerializationException) {
            setAside(default)
        } catch (e: IllegalArgumentException) {
            setAside(default)
        }
    }

    private fun setAside(default: T): T {
        Files.move(file.toPath(), File(file.path + ".bad").toPath(), REPLACE_EXISTING)
        return default
    }
}
