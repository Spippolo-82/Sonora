package io.ymusic.ui.connect

import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackState
import io.ymusic.player.Player
import io.ymusic.player.QueueOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import projectcommon.json.boolOrNull
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objects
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
 * Rufin Connect's handoff and remote control between Sonora devices: move the queue to another device or take
 * one from it (the giving device pauses), see what it plays and control it. YouTube items and server songs
 * travel; files on the giving device don't.
 */
class DeviceConnect(val transport: ConnectTransport, private val player: Player) {
    init {
        transport.serve(::answer)
    }

    private val handlers = mutableMapOf<String, suspend (peerId: String, message: JsonObject) -> JsonObject>()

    /** Answers linked devices' requests of type [type] with [handler], run on the main thread. */
    fun handle(type: String, handler: suspend (peerId: String, message: JsonObject) -> JsonObject) {
        handlers[type] = handler
    }

    /** Set while a screen of this device waits for a linked device's accounts. */
    var accountInbox: AccountInbox? = null

    /** Set while a screen of this device shows its code to hand accounts to the device that scans it. */
    var accountOutbox: AccountOutbox? = null

    /** Saves the accounts besides YouTube; the app sets it. */
    var accountImporter: (suspend (SharedAccounts) -> Unit)? = null

    /** Hands [peerId] the accounts the user picked; refused unless a screen there waits for them. */
    suspend fun sendAccounts(peerId: String, accounts: SharedAccounts) {
        transport.request(peerId, buildJsonObject { put("t", "accounts"); put("accounts", accounts.toJson()) })
    }

    /** Takes the accounts [peerId] offers on its screen and saves them here, as [receive] does; returns them. */
    suspend fun pullAccounts(peerId: String, inbox: AccountInbox): SharedAccounts {
        val answer = transport.request(peerId, buildJsonObject { put("t", "accounts.pull") })
        val accounts = SharedAccounts.parse(answer["accounts"] as? JsonObject ?: JsonObject(emptyMap()))
        receive(inbox, accounts)
        return accounts
    }

    private suspend fun receive(inbox: AccountInbox, accounts: SharedAccounts) {
        accountImporter?.invoke(accounts.copy(youtube = emptyList()))
        if (accounts.youtube.isNotEmpty() && !inbox.youtube(accounts.youtube)) {
            throw ConnectException(ConnectException.Reason.Refused, "accounts: the YouTube cookies were turned down")
        }
        inbox.received(accounts)
    }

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
        withContext(Dispatchers.Main) { player.pause() }
    }

    suspend fun control(peerId: String, action: RemoteControl) {
        transport.request(peerId, buildJsonObject { put("t", "control"); put("action", action.wire) })
    }

    private suspend fun answer(peerId: String, message: JsonObject): JsonObject = withContext(Dispatchers.Main) {
        when (message.stringOrNull("t")) {
            "state" -> state()
            "take" -> queue().also { player.pause() }
            "play" -> {
                play(message["queue"] as? JsonObject ?: throw ConnectException(ConnectException.Reason.Failed, "play: no queue"))
                JsonObject(emptyMap())
            }
            "accounts" -> {
                val inbox = accountInbox ?: throw ConnectException(ConnectException.Reason.Refused, "accounts: no screen waits for them")
                receive(inbox, SharedAccounts.parse(message["accounts"] as? JsonObject ?: JsonObject(emptyMap())))
                JsonObject(emptyMap())
            }
            "accounts.pull" -> {
                val outbox = accountOutbox ?: throw ConnectException(ConnectException.Reason.Refused, "accounts.pull: no screen offers them")
                outbox.sent(transport.peers.value.firstOrNull { it.id == peerId }?.name ?: peerId)
                buildJsonObject { put("accounts", outbox.accounts.toJson()) }
            }
            "control" -> {
                when (message.stringOrNull("action")) {
                    RemoteControl.Toggle.wire -> player.togglePlay()
                    RemoteControl.Next.wire -> player.skipNext()
                    RemoteControl.Previous.wire -> player.skipPrev()
                    else -> throw ConnectException(ConnectException.Reason.Failed, "control: unknown action")
                }
                JsonObject(emptyMap())
            }
            else -> handlers[message.stringOrNull("t")]?.invoke(peerId, message)
                ?: throw ConnectException(ConnectException.Reason.Failed, "unknown request ${message.stringOrNull("t")}")
        }
    }

    private fun isPlaying(): Boolean {
        val prepared = player.status.value.state as? PlaybackState.Prepared ?: return false
        return prepared.playWhenReady && !prepared.ended
    }

    private fun state(): JsonObject {
        val item = player.queue.value.currentItem ?: return JsonObject(emptyMap())
        val progress = player.progress.value
        return buildJsonObject {
            put("title", item.displayTitle)
            item.displaySubtitle?.let { put("subtitle", it) }
            item.displayThumbnailUrl?.takeIf { it.startsWith("http") }?.let { put("thumb", it) }
            put("playing", isPlaying())
            put("position", progress.positionMs)
            put("duration", progress.durationMs.coerceAtLeast(0L))
        }
    }

    /** The queue from the current item on, as far as it can play elsewhere. */
    private fun queue(): JsonObject {
        val queue = player.queue.value
        val current = queue.currentItem?.takeIf(::travels)
            ?: throw ConnectException(ConnectException.Reason.NothingToPlay, "current item can't play elsewhere")
        val items = queue.items.filter(::travels)
        return buildJsonObject {
            putJsonArray("items") { items.forEach { item -> addJsonObject { encode(item) } } }
            put("index", items.indexOf(current))
            put("position", player.progress.value.positionMs)
            put("playing", isPlaying())
            put("shuffle", queue.shuffle)
            put("loop", queue.loopMode.name)
        }
    }

    private suspend fun play(queue: JsonObject) {
        val items = queue.objects("items").mapNotNull(::decode)
        if (items.isEmpty()) throw ConnectException(ConnectException.Reason.NothingToPlay, "empty queue")
        val index = (queue.intOrNull("index") ?: 0).coerceIn(0, items.lastIndex)
        withContext(Dispatchers.Main) {
            player.setShuffle(queue.boolOrNull("shuffle") == true)
            LoopMode.entries.firstOrNull { it.name == queue.stringOrNull("loop") }?.let(player::setLoopMode)
            player.setQueue(
                items,
                playIndex = index,
                startPositionMs = queue.longOrNull("position") ?: 0L,
                playWhenReady = queue.boolOrNull("playing") != false,
                origin = QueueOrigin.Playlist,
            )
        }
    }

    internal companion object {
        fun command(type: String) = buildJsonObject { put("t", type) }

        fun travels(item: PlayableItem): Boolean = when (item) {
            is PlayableItem.YtMedia -> true
            is PlayableItem.LocalMedia -> item.uri.startsWith("https://") || item.uri.startsWith("http://")
        }

        fun JsonObjectBuilder.encode(item: PlayableItem) {
            when (item) {
                is PlayableItem.YtMedia -> {
                    put("kind", "yt")
                    put("videoId", item.videoId)
                    item.title?.let { put("title", it) }
                    item.artist?.let { put("artist", it) }
                    item.thumbnailUrl?.let { put("thumb", it) }
                    item.duration?.let { put("durationText", it) }
                    item.durationMs?.let { put("duration", it) }
                    put("live", item.live)
                    item.channelUrl?.let { put("channel", it) }
                }
                is PlayableItem.LocalMedia -> {
                    put("kind", "stream")
                    put("uri", item.uri)
                    item.title?.let { put("title", it) }
                    item.artist?.let { put("artist", it) }
                    item.album?.let { put("album", it) }
                    item.thumbnailUrl?.let { put("thumb", it) }
                    item.durationMs?.let { put("duration", it) }
                }
            }
        }

        fun decode(o: JsonObject): PlayableItem? = when (o.stringOrNull("kind")) {
            "yt" -> o.stringOrNull("videoId")?.let { videoId ->
                PlayableItem.YtMedia(
                    videoId = videoId,
                    title = o.stringOrNull("title"),
                    artist = o.stringOrNull("artist"),
                    thumbnailUrl = o.stringOrNull("thumb"),
                    duration = o.stringOrNull("durationText"),
                    durationMs = o.longOrNull("duration"),
                    live = o.boolOrNull("live") == true,
                    channelUrl = o.stringOrNull("channel"),
                )
            }
            "stream" -> o.stringOrNull("uri")?.takeIf { it.startsWith("https://") || it.startsWith("http://") }?.let { uri ->
                PlayableItem.LocalMedia(
                    uri = uri,
                    title = o.stringOrNull("title"),
                    artist = o.stringOrNull("artist"),
                    album = o.stringOrNull("album"),
                    thumbnailUrl = o.stringOrNull("thumb"),
                    durationMs = o.longOrNull("duration"),
                )
            }
            else -> null
        }
    }
}
