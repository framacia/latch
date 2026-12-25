package app.latch.ai

import app.latch.core.Kind
import com.google.ai.edge.litertlm.*

/** Sorts a reason for opening an app. */
fun interface Sorter {
    suspend fun sort(text: String): Kind
}

private const val RULES = """You sort the reason a person gives for opening an app on their phone. Answer with one word.

urgent: health, danger, or someone needs help now.
task: something specific to get done, like answering a person, work, school, family plans, looking up how to do something, or posting their own photo.
fun: passing time, like boredom, scrolling, browsing, relaxing, can't sleep, or avoiding something.
unclear: no reason given, only a greeting, a plea or an order."""

private val EXAMPLES = listOf(
    "I have to answer my landlord" to "task",
    "I'm bored" to "fun",
    "open it" to "unclear",
    "me caí y necesito ayuda" to "urgent",
    "ver cómo se arregla un cierre, 10 min" to "task",
    "quiero relajarme un rato" to "fun",
    "cinco minutos, por favor" to "unclear",
    "see what people are posting" to "fun",
    "mandarle la tarea a mi maestra" to "task",
)

private val ANSWER = ResponseFormat.regex("urgent|task|fun|unclear")

/** The model itself. Slow to open and heavy in memory, so open it late and close it soon. Not thread-safe. */
class LoadedModel(path: String, cacheDir: String?, private val examplesAsChat: Boolean) : AutoCloseable {
    private val engine = Engine(EngineConfig(modelPath = path, backend = Backend.CPU(), maxNumTokens = 1024, cacheDir = cacheDir)).also { it.initialize() }
    private var ready: Conversation? = null

    /** Reads the instructions ahead of time, so an answer only has to read what the person wrote. */
    fun prepare() {
        if (ready == null) ready = converse()
    }

    fun sort(text: String): Kind {
        val said = text.replace('"', '\'').replace('\n', ' ').take(MAX_CHARS)
        val conversation = ready ?: converse()
        ready = null
        val answer = conversation.use {
            it.sendMessage(if (examplesAsChat) said else "\"$said\" ->", maxOutputToken = 8, responseFormat = ANSWER)
                .contents.contents.filterIsInstance<Content.Text>().joinToString("") { c -> c.text }
        }
        return Kind.valueOf(answer.trim().uppercase())
    }

    private fun converse(): Conversation {
        val system = if (examplesAsChat) RULES else RULES + "\n\nExamples:\n" + EXAMPLES.joinToString("\n") { (said, kind) -> "\"$said\" -> $kind" }
        return engine.createConversation(ConversationConfig(
            systemInstruction = Contents.of(system),
            initialMessages = if (examplesAsChat) EXAMPLES.flatMap { (said, kind) -> listOf(Message.user(said), Message.model(kind)) } else emptyList(),
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 1),
            thinkingConfig = ThinkingConfig(false),
            prefillPrefaceOnInit = true,
            enableResponseFormat = true,
        ))
    }

    override fun close() {
        ready?.close()
        engine.close()
    }

    private companion object {
        /** Enough for a reason; more would only make the phone read longer. */
        const val MAX_CHARS = 400
    }
}
