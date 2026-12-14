package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import projectcommon.json.stringOrNull
import java.io.IOException
import java.util.concurrent.TimeUnit

/** What arrives on a relay subscription: it [Opened], or a [Message] came in on a topic. */
internal sealed interface RelayEvent {
    data object Opened : RelayEvent

    data class Message(val topic: String, val text: String) : RelayEvent
}

/** A minimal ntfy client: publish text to a topic, and stream new messages of a set of topics. */
internal class NtfyRelay(server: String, private val log: Logger?) {
    private val base = server.trimEnd('/')

    /** Throws [ConnectException] with [ConnectException.Reason.Busy] when the server rate-limits this device. */
    suspend fun publish(topic: String, text: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$base/$topic")
            .header("X-Cache", "no")
            .header("X-Firebase", "no")
            .post(text.toRequestBody(TEXT))
            .build()
        try {
            client.newCall(request).execute().use { response ->
                when (response.code) {
                    in 200..299 -> Unit
                    429 -> throw ConnectException(ConnectException.Reason.Busy, "the relay rate-limited this device")
                    else -> throw ConnectException(ConnectException.Reason.Offline, "the relay answered ${response.code}")
                }
            }
        } catch (e: IOException) {
            throw ConnectException(ConnectException.Reason.Offline, "the relay could not be reached", e)
        }
    }

    /**
     * New messages on [topics], reconnecting with a growing pause whenever the stream drops. The buffer keeps the
     * blocking reads in a producer of their own even for a collector already on the IO dispatcher.
     */
    fun subscribe(topics: Collection<String>): Flow<RelayEvent> = flow {
        var pause = 2_000L
        while (true) {
            val call = client.newCall(Request.Builder().url("$base/${topics.joinToString(",")}/json").build())
            try {
                coroutineScope {
                    // A blocked read ignores cancellation; cancelling the call is what ends it.
                    val canceller = launch {
                        try {
                            awaitCancellation()
                        } finally {
                            call.cancel()
                        }
                    }
                    try {
                        call.execute().use { response ->
                            if (!response.isSuccessful) throw IOException("the relay answered ${response.code} to a subscription")
                            val source = response.body.source()
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val line = source.readUtf8Line() ?: break
                                val event = parse(line) ?: continue
                                pause = 2_000L
                                emit(event)
                            }
                        }
                    } finally {
                        canceller.cancel()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                log?.log(Logger.Level.INFO, "the relay subscription dropped; reconnecting", e)
            }
            delay(pause)
            pause = (pause * 2).coerceAtMost(60_000L)
        }
    }.flowOn(Dispatchers.IO).buffer(Channel.BUFFERED)

    private fun parse(line: String): RelayEvent? {
        if (line.isBlank()) return null
        val o = try {
            Json.parseToJsonElement(line) as? JsonObject
        } catch (e: IllegalArgumentException) {
            log?.log(Logger.Level.INFO, "an unreadable relay line", e)
            null
        } ?: return null
        return when (o.stringOrNull("event")) {
            "open" -> RelayEvent.Opened
            "message" -> RelayEvent.Message(o.stringOrNull("topic") ?: return null, o.stringOrNull("message") ?: return null)
            else -> null
        }
    }

    companion object {
        const val DEFAULT_SERVER = "https://ntfy.sh"

        private val TEXT = "text/plain; charset=utf-8".toMediaType()

        /** ntfy sends a keepalive every 45 s, so a quiet minute and a half means the stream is gone. */
        private val client: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }
}
