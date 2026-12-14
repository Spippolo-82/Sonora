package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectFeature
import io.sonora.core.spi.ConnectPeer
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.PlaybackControl
import io.sonora.core.spi.RoomLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.boolOrNull
import projectcommon.json.longOrNull
import projectcommon.json.stringOrNull

/** What a linked device is playing, as its Connect card shows it. */
data class RemotePlayback(
    val title: String,
    val subtitle: String?,
    val thumbnailUrl: String?,
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
)

enum class RemoteControl(val wire: String) { Toggle("toggle"), Next("next"), Previous("previous") }

/**
 * Sonora Connect over [transport]: the [ConnectFeature] the app and other features use, and the handoff and remote
 * control between Sonora devices: move the queue to another device or take one from it (the giving device
 * pauses), see what it plays and control it. The player is the app's [PlaybackControl] in [features].
 */
class DeviceConnect(val transport: ConnectTransport, private val features: FeatureRegistry) : ConnectFeature {
    private val handlers = mutableMapOf<String, suspend (peerId: String, message: JsonObject) -> JsonObject>()

    init {
        transport.serve(::answer)
    }

    override val enabled: StateFlow<Boolean> get() = transport.enabled

    override suspend fun setEnabled(on: Boolean) = transport.setEnabled(on)

    override val internet: StateFlow<Boolean> get() = transport.internet

    override val deviceName: StateFlow<String> get() = transport.deviceName

    override val peers: StateFlow<List<ConnectPeer>> get() = transport.peers

    override fun newLinkCode(): String = transport.newLinkCode()

    override suspend fun newQrInvite(): String? = transport.newQrInvite()

    override suspend fun pairWithQr(invite: String): String = transport.pairWithQr(invite)

    override fun room(code: String): RoomLink = transport.room(code)

    override suspend fun request(peerId: String, message: JsonObject): JsonObject = transport.request(peerId, message)

    override fun handle(type: String, handler: suspend (peerId: String, message: JsonObject) -> JsonObject) {
        handlers[type] = handler
    }

    override suspend fun errorMessage(error: ConnectException): String = errorText(error)

    suspend fun playback(peerId: String): RemotePlayback? {
        val state = transport.request(peerId, command("state"))
        val title = state.stringOrNull("title") ?: return null
        return RemotePlayback(
            title = title,
            subtitle = state.stringOrNull("subtitle"),
            thumbnailUrl = state.stringOrNull("thumb"),
            playing = state.boolOrNull("playing") == true,
            positionMs = state.longOrNull("position") ?: 0L,
            durationMs = state.longOrNull("duration") ?: 0L,
        )
    }

    /** Plays [peerId]'s queue here from where it was; it pauses there. */
    suspend fun takeFrom(peerId: String) {
        play(transport.request(peerId, command("take")))
    }

    /** Plays this queue on [peerId] from where it is here, then pauses here. */
    suspend fun sendTo(peerId: String) {
        val queue = withContext(Dispatchers.Main) { queue() }
        transport.request(peerId, buildJsonObject { put("t", "play"); put("queue", queue) })
        withContext(Dispatchers.Main) { playback().pause() }
    }

    suspend fun control(peerId: String, action: RemoteControl) {
        transport.request(peerId, buildJsonObject { put("t", "control"); put("action", action.wire) })
    }

    private fun playback(): PlaybackControl =
        features.get<PlaybackControl>() ?: throw ConnectException(ConnectException.Reason.NothingToPlay, "no player here yet")

    private suspend fun answer(peerId: String, message: JsonObject): JsonObject = withContext(Dispatchers.Main) {
        when (message.stringOrNull("t")) {
            "state" -> state()
            "take" -> queue().also { playback().pause() }
            "play" -> {
                play(message["queue"] as? JsonObject ?: throw ConnectException(ConnectException.Reason.Failed, "play: no queue"))
                JsonObject(emptyMap())
            }
            "control" -> {
                val control = playback()
                when (message.stringOrNull("action")) {
                    RemoteControl.Toggle.wire -> control.togglePlay()
                    RemoteControl.Next.wire -> control.skipNext()
                    RemoteControl.Previous.wire -> control.skipPrevious()
                    else -> throw ConnectException(ConnectException.Reason.Failed, "control: unknown action")
                }
                JsonObject(emptyMap())
            }
            else -> handlers[message.stringOrNull("t")]?.invoke(peerId, message)
                ?: throw ConnectException(ConnectException.Reason.Failed, "unknown request ${message.stringOrNull("t")}")
        }
    }

    private fun state(): JsonObject {
        val control = features.get<PlaybackControl>() ?: return JsonObject(emptyMap())
        val item = control.nowPlaying.value ?: return JsonObject(emptyMap())
        val head = control.head.value
        return buildJsonObject {
            put("title", item.title)
            item.subtitle?.let { put("subtitle", it) }
            item.artworkUrl?.takeIf { it.startsWith("http") }?.let { put("thumb", it) }
            put("playing", head.playing)
            put("position", head.positionMs)
            put("duration", head.durationMs.coerceAtLeast(0L))
        }
    }

    /** The queue from the current item on, as far as it can play elsewhere. */
    private fun queue(): JsonObject = playback().handoffQueue()
        ?: throw ConnectException(ConnectException.Reason.NothingToPlay, "current item can't play elsewhere")

    private suspend fun play(queue: JsonObject) {
        val played = withContext(Dispatchers.Main) { playback().playHandoff(queue) }
        if (!played) throw ConnectException(ConnectException.Reason.NothingToPlay, "empty queue")
    }

    private companion object {
        fun command(type: String) = buildJsonObject { put("t", type) }
    }
}
