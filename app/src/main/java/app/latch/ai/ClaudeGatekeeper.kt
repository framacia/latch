package app.latch.ai

import androidx.annotation.StringRes
import app.latch.R
import app.latch.core.*
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.core.jsonMapper
import com.anthropic.errors.*
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Duration

data class ModelChoice(val id: String, val label: String, @StringRes val note: Int)

val MODELS = listOf(
    ModelChoice("claude-opus-5-6", "Opus 5.6", R.string.model_opus),
    ModelChoice("claude-sonnet-5-6", "Sonnet 5.6", R.string.model_sonnet),
    ModelChoice("claude-haiku-5-5", "Haiku 5.5", R.string.model_haiku),
)

class ClaudeGatekeeper(
    private val apiKey: () -> String?,
    private val baseUrl: String? = null,
    private val retries: Int = 1,
    /** How long to wait for an answer, retries included, before offering the one-minute route. */
    private val patience: Long = 40_000,
) : Gatekeeper {

    @Serializable
    private data class Wire(val reply: String, val decision: String, val minutes: Int = 0)

    private val json = Json { ignoreUnknownKeys = true }
    private var cached: Pair<String, AnthropicClient>? = null

    override suspend fun decide(context: CheckInContext, turns: List<Turn>): GateReply {
        val text = ask(context.settings, systemPrompt(context, mustDecide = turns.count { it.fromUser } >= 5), turns, DECISION_FORMAT)
        val wire = try {
            json.decodeFromString<Wire>(text)
        } catch (e: SerializationException) {
            throw GatekeeperException(Trouble.OTHER, e)
        }
        val decision = when (wire.decision) {
            "pass" -> Decision.Pass(wire.minutes)
            "hold" -> Decision.Hold
            else -> Decision.Ask
        }
        return GateReply(wire.reply.trim(), decision, text)
    }

    /** Thinking out loud, with no app at stake. */
    suspend fun chat(settings: GatekeeperSettings, turns: List<Turn>): String =
        ask(settings, chatPrompt(settings), turns, null).trim()

    /**
     * The library's first request spends a while working out how to write its messages, which is slow
     * on a phone. Doing that ahead of time keeps it out of the wait for an answer. Sends nothing.
     */
    suspend fun warmUp(settings: GatekeeperSettings) = withContext(Dispatchers.IO) {
        try {
            val key = apiKey()?.takeIf { it.isNotBlank() } ?: return@withContext
            client(key)
            jsonMapper().writeValueAsString(request(settings, "", listOf(Turn(true, "Hello")), DECISION_FORMAT)._body())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only a head start. If something is wrong, the real request will report it.
        }
    }

    private suspend fun ask(settings: GatekeeperSettings, system: String, turns: List<Turn>, format: BetaJsonOutputFormat?): String {
        val key = apiKey()?.takeIf { it.isNotBlank() } ?: throw GatekeeperException(Trouble.NO_KEY)
        val message = try {
            withTimeout(patience) { runInterruptible(Dispatchers.IO) { client(key).beta().messages().create(request(settings, system, turns, format)) } }
        } catch (e: TimeoutCancellationException) {
            throw GatekeeperException(Trouble.NO_CONNECTION, e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnauthorizedException) {
            throw GatekeeperException(Trouble.BAD_KEY, e)
        } catch (e: PermissionDeniedException) {
            throw GatekeeperException(Trouble.BAD_KEY, e)
        } catch (e: PaymentRequiredException) {
            throw GatekeeperException(Trouble.BILLING, e)
        } catch (e: RateLimitException) {
            throw GatekeeperException(Trouble.BUSY, e)
        } catch (e: InternalServerException) {
            throw GatekeeperException(Trouble.BUSY, e)
        } catch (e: AnthropicServiceException) {
            throw GatekeeperException(if (e.statusCode() >= 500) Trouble.BUSY else Trouble.OTHER, e)
        } catch (e: AnthropicIoException) {
            throw GatekeeperException(Trouble.NO_CONNECTION, e)
        } catch (e: AnthropicException) {
            throw GatekeeperException(Trouble.OTHER, e)
        }
        return message.textOrThrow()
    }

    private fun request(settings: GatekeeperSettings, system: String, turns: List<Turn>, format: BetaJsonOutputFormat?): MessageCreateParams {
        val output = BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW)
        format?.let(output::format)
        val params = MessageCreateParams.builder()
            .model(settings.model)
            .maxTokens(4_000)
            .system(system)
            .outputConfig(output.build())
        // A declined request is retried on another model. Haiku has no such fallback.
        if ("haiku" !in settings.model) params.fallbacksDefault().addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
        // A conversation has to start with the user; the prompt already mentions the opening line.
        turns.dropWhile { !it.fromUser }.forEach {
            if (it.fromUser) params.addUserMessage(it.text) else params.addAssistantMessage(it.raw ?: it.text)
        }
        return params.build()
    }

    private fun BetaMessage.textOrThrow(): String {
        if (stopReason().orElse(null) != BetaStopReason.END_TURN) throw GatekeeperException(Trouble.OTHER)
        return content().mapNotNull { it.text().orElse(null)?.text() }.lastOrNull()?.takeIf { it.isNotBlank() }
            ?: throw GatekeeperException(Trouble.OTHER)
    }

    @Synchronized
    private fun client(key: String): AnthropicClient {
        cached?.let { (k, c) -> if (k == key) return c }
        val builder = AnthropicOkHttpClient.builder().apiKey(key).maxRetries(retries).timeout(Duration.ofSeconds(35))
        baseUrl?.let(builder::baseUrl)
        return builder.build().also { cached = key to it }
    }

    private companion object {
        val DECISION_FORMAT: BetaJsonOutputFormat by lazy {
            BetaJsonOutputFormat.builder().schema(
                BetaJsonOutputFormat.Schema.builder()
                    .putAdditionalProperty("type", JsonValue.from("object"))
                    .putAdditionalProperty("properties", JsonValue.from(mapOf(
                        "reply" to mapOf("type" to "string", "description" to "What you say to them"),
                        "decision" to mapOf("type" to "string", "enum" to listOf("ask", "pass", "hold")),
                        "minutes" to mapOf("type" to "integer", "description" to "Length of the pass, else 0"),
                    )))
                    .putAdditionalProperty("required", JsonValue.from(listOf("reply", "decision", "minutes")))
                    .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                    .build(),
            ).build()
        }
    }
}
