package io.ymusic.ui.rooms

import io.sonora.core.playback.HandoffWire
import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectFeature
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.RoomLink
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServers
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerSong
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackState
import io.ymusic.player.Player
import io.ymusic.player.QueueOrigin
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.server.playable
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okio.ByteString.Companion.encodeUtf8
import projectcommon.json.boolOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull
import kotlin.math.abs
import kotlin.random.Random
import kotlin.time.Clock

/** The room this device is in: [hosting] it, or following [hostName]; [unavailable] names a song it can't play. */
data class RoomState(
    val code: String,
    val hosting: Boolean,
    val hostName: String?,
    val members: List<String>,
    val unavailable: String? = null,
)

sealed interface RoomEvent {
    data object Closed : RoomEvent

    data class Failed(val error: Throwable) : RoomEvent
}

/**
 * Group listening: the host's device says what it plays over the room's relay channel and every guest plays the
 * same, in step. YouTube items and public streams play as they are. A song from the host's music server plays from
 * the guest's own account on that same server (only a hash of the server's address is shared, never a stream URL,
 * which carries the host's credentials); a guest without one, and anyone for the host's own files, gets the song
 * from YouTube, or skips it when nothing matches.
 */
class ListeningRooms(
    private val features: FeatureRegistry,
    private val player: Player,
    private val settings: SettingsStore,
    private val servers: MusicServers,
    private val server: StateFlow<MusicServer?>,
    private val findOnYoutube: suspend (query: String) -> PlayableItem.YtMedia?,
    private val scope: CoroutineScope,
    log: Logger?,
) {
    private val log = log?.fork("rooms")
    private val current = MutableStateFlow<RoomState?>(null)
    val state: StateFlow<RoomState?> = current
    private val eventFlow = MutableSharedFlow<RoomEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<RoomEvent> = eventFlow

    private var job: Job? = null
    private var link: RoomLink? = null
    private var memberId = ""

    private val transport: ConnectFeature
        get() = features.get<ConnectFeature>() ?: throw ConnectException(ConnectException.Reason.Offline, "rooms: Connect is not installed")

    /** Opens a new room and returns its code. Throws [ConnectException] when there is no relay. */
    fun host(): String {
        val code = transport.newLinkCode()
        start(code, hosting = true)
        return code
    }

    /** Joins the room of [code]; throws [ConnectException] for a code that can't be one. */
    fun join(code: String) = start(code, hosting = false)

    fun leave() {
        val room = current.value ?: return
        val l = link
        job?.cancel()
        job = null
        link = null
        current.value = null
        if (l != null) {
            scope.launch {
                sendQuietly(l, buildJsonObject { put("t", if (room.hosting) "x" else "l"); put("i", memberId) })
            }
        }
    }

    private fun start(code: String, hosting: Boolean) {
        val room = transport.room(code)
        leave()
        link = room
        memberId = Random.nextBytes(6).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        current.value = RoomState(code, hosting, hostName = if (hosting) transport.deviceName.value else null, members = emptyList())
        job = scope.launch {
            try {
                if (hosting) runHost(room) else runGuest(room)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "the listening room stopped", e)
                if (link === room) {
                    link = null
                    current.value = null
                }
                eventFlow.tryEmit(RoomEvent.Failed(e))
            }
        }
    }

    // ---- host ----

    private data class Member(val name: String, val seenMs: Long)

    private data class Sent(val key: String, val playing: Boolean, val positionMs: Long, val atMs: Long)

    private suspend fun runHost(room: RoomLink) = coroutineScope {
        val members = MutableStateFlow<Map<String, Member>>(emptyMap())
        val force = MutableStateFlow(true)
        launch {
            room.messages.collect { message ->
                when (message.stringOrNull("t")) {
                    null -> force.value = true
                    "j" -> {
                        val id = message.stringOrNull("i") ?: return@collect
                        val name = message.stringOrNull("n")?.take(NAME_MAX) ?: return@collect
                        if (id !in members.value) force.value = true
                        members.update { it + (id to Member(name, now())) }
                    }
                    "l" -> message.stringOrNull("i")?.let { id -> members.update { it - id } }
                    "p" -> {
                        val id = message.stringOrNull("i") ?: return@collect
                        val sentAt = message.longOrNull("c") ?: return@collect
                        sendQuietly(room, buildJsonObject { put("t", "q"); put("i", id); put("c", sentAt); put("h", now()) })
                    }
                }
            }
        }
        var sent: Sent? = null
        var encoded: Pair<String, JsonObject>? = null
        var quietUntil = 0L
        while (true) {
            delay(HOST_TICK_MS)
            val now = now()
            members.update { all -> all.filterValues { now - it.seenMs < MEMBER_GONE_MS } }
            val names = members.value.values.map { it.name }.sorted()
            current.update { it?.copy(members = names) }
            if (now < quietUntil) continue
            val item = player.queue.value.currentItem ?: continue
            val key = keyOf(item)
            val playing = isPlaying()
            val position = player.progress.value.positionMs
            val last = sent
            val expected = last?.let { it.positionMs + if (it.playing) now - it.atMs else 0L }
            val changed = force.value || last == null || last.key != key || last.playing != playing ||
                abs((expected ?: 0L) - position) > HOST_DRIFT_MS || now - last.atMs > HEARTBEAT_MS
            if (!changed) continue
            val wire = encoded?.takeIf { it.first == key }?.second ?: encodeForRoom(item).also { encoded = key to it }
            val message = buildJsonObject {
                put("t", "s")
                put("n", transport.deviceName.value)
                put("item", wire)
                put("playing", playing)
                put("pos", position)
                put("at", now)
                putJsonArray("m") { names.forEach { add(JsonPrimitive(it)) } }
            }
            try {
                room.send(message)
                sent = Sent(key, playing, position, now)
                force.value = false
            } catch (e: ConnectException) {
                log?.log(Logger.Level.INFO, "a room update could not be sent; trying again shortly", e)
                quietUntil = now + RETRY_AFTER_MS
            }
        }
    }

    private fun encodeForRoom(item: PlayableItem): JsonObject = when (item) {
        is PlayableItem.YtMedia -> buildJsonObject { with(HandoffWire) { encode(item) } }
        is PlayableItem.LocalMedia -> {
            val owner = serverSongOf(item.uri)
            when {
                owner != null -> buildJsonObject {
                    put("kind", "server")
                    put("srv", serverTag(owner.first))
                    put("id", owner.second)
                    item.title?.let { put("title", it) }
                    item.artist?.let { put("artist", it) }
                    item.album?.let { put("album", it) }
                    item.durationMs?.let { put("duration", it) }
                }
                item.uri.startsWith("https://") || item.uri.startsWith("http://") -> buildJsonObject { with(HandoffWire) { encode(item) } }
                else -> buildJsonObject {
                    put("kind", "meta")
                    item.title?.let { put("title", it) }
                    item.artist?.let { put("artist", it) }
                    item.durationMs?.let { put("duration", it) }
                }
            }
        }
    }

    /** The account and song id of a stream from any added server, active or not: such a URL is never shared. */
    private fun serverSongOf(uri: String): Pair<ServerAccount, String>? {
        val servers = listOfNotNull(server.value) + servers.accounts().map { servers.create(it) }
        return servers.firstNotNullOfOrNull { s -> s.songIdOf(uri)?.let { s.account to it } }
    }

    // ---- guest ----

    /** Where the host's playhead was at host time [atMs], and whether it moves on from there. */
    private data class HostPlayhead(val positionMs: Long, val atMs: Long, val playing: Boolean) {
        fun at(hostNowMs: Long): Long = positionMs + if (playing) (hostNowMs - atMs).coerceIn(0L, MAX_EXTRAPOLATE_MS) else 0L
    }

    private suspend fun runGuest(room: RoomLink) = coroutineScope {
        val join = buildJsonObject {
            put("t", "j")
            put("i", memberId)
            put("n", transport.deviceName.value)
        }
        launch {
            while (true) {
                delay(REJOIN_MS)
                sendQuietly(room, join)
            }
        }
        val clock = HostClock()
        launch {
            var pings = 0
            while (true) {
                sendQuietly(room, buildJsonObject { put("t", "p"); put("i", memberId); put("c", now()) })
                pings++
                delay(if (pings < QUICK_PINGS) QUICK_PING_MS else PING_MS)
            }
        }
        val updates = MutableStateFlow<JsonObject?>(null)
        var appliedWire: JsonObject? = null
        var appliedKey: String? = null
        var playhead: HostPlayhead? = null
        var settledAt = 0L
        val applying = launch {
            updates.collectLatest { message ->
                message ?: return@collectLatest
                val wire = message.objectOrNull("item") ?: return@collectLatest
                val playing = message.boolOrNull("playing") == true
                val reported = HostPlayhead(message.longOrNull("pos") ?: 0L, message.longOrNull("at") ?: clock.hostNow(), playing)
                playhead = reported
                val members = (message["m"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content.take(NAME_MAX) }.orEmpty()
                current.update { it?.copy(hostName = message.stringOrNull("n")?.take(NAME_MAX), members = members) }
                val onIt = appliedKey != null && withContext(Dispatchers.Main) { player.queue.value.currentItem?.let(::keyOf) } == appliedKey
                if (wire != appliedWire || !onIt) {
                    val item = mapForGuest(wire)
                    appliedWire = wire
                    appliedKey = item?.let(::keyOf)
                    current.update { it?.copy(unavailable = if (item == null) wire.stringOrNull("title") ?: "" else null) }
                    withContext(Dispatchers.Main) {
                        if (item == null) {
                            player.pause()
                        } else {
                            player.setQueue(listOf(item), playIndex = 0, startPositionMs = reported.at(clock.hostNow()), playWhenReady = playing, origin = QueueOrigin.Playlist)
                        }
                    }
                    settledAt = now() + SETTLE_MS
                } else if (appliedKey != null) {
                    withContext(Dispatchers.Main) {
                        if (playing != isPlaying()) if (playing) player.play() else player.pause()
                    }
                }
            }
        }
        launch {
            while (true) {
                delay(GUEST_CHECK_MS)
                val head = playhead ?: continue
                if (appliedKey == null || now() < settledAt) continue
                withContext(Dispatchers.Main) {
                    if (player.queue.value.currentItem?.let(::keyOf) != appliedKey) return@withContext
                    if (head.playing && !isPlaying()) return@withContext
                    val expected = head.at(clock.hostNow())
                    if (abs(player.progress.value.positionMs - expected) > GUEST_DRIFT_MS) {
                        player.seekTo(expected + SEEK_LEAD_MS)
                        settledAt = now() + SETTLE_MS
                    }
                }
            }
        }
        room.messages.takeWhile { it.stringOrNull("t") != "x" }.collect { message ->
            when (message.stringOrNull("t")) {
                null -> sendQuietly(room, join)
                "s" -> updates.value = message
                "q" -> if (message.stringOrNull("i") == memberId) {
                    val sentAt = message.longOrNull("c")
                    val hostAt = message.longOrNull("h")
                    if (sentAt != null && hostAt != null) clock.sample(sentAt, hostAt, now())
                }
            }
        }
        applying.cancel()
        if (link === room) {
            link = null
            current.value = null
        }
        eventFlow.tryEmit(RoomEvent.Closed)
        coroutineContext.cancelChildren()
    }

    /**
     * The host's clock as seen from here: each ping's round trip gives an offset, and the one with the shortest trip
     * is trusted most. Zero until a host that answers pings has answered one.
     */
    private class HostClock {
        private var offsetMs = 0L
        private var bestRoundTripMs = Long.MAX_VALUE

        fun sample(sentAtMs: Long, hostAtMs: Long, receivedAtMs: Long) {
            val roundTrip = receivedAtMs - sentAtMs
            if (roundTrip < 0 || roundTrip > MAX_ROUND_TRIP_MS) return
            if (bestRoundTripMs != Long.MAX_VALUE && roundTrip > bestRoundTripMs + ROUND_TRIP_SLACK_MS) return
            bestRoundTripMs = minOf(bestRoundTripMs, roundTrip)
            offsetMs = hostAtMs - (sentAtMs + roundTrip / 2)
        }

        fun hostNow(): Long = now() + offsetMs
    }

    private suspend fun mapForGuest(wire: JsonObject): PlayableItem? = when (wire.stringOrNull("kind")) {
        "server" -> {
            val mine = server.value
            val id = wire.stringOrNull("id")
            if (mine != null && id != null && serverTag(mine.account) == wire.stringOrNull("srv")) {
                val song = ServerSong(
                    id = id,
                    title = wire.stringOrNull("title").orEmpty(),
                    artist = wire.stringOrNull("artist"),
                    album = wire.stringOrNull("album"),
                    albumId = null,
                    durationMs = wire.longOrNull("duration"),
                    track = null,
                    disc = null,
                    coverId = id,
                )
                mine.playable(listOf(song)).firstOrNull()
            } else {
                youtubeMatch(wire)
            }
        }
        "meta" -> youtubeMatch(wire)
        else -> HandoffWire.decode(wire)
    }

    private suspend fun youtubeMatch(wire: JsonObject): PlayableItem? {
        val title = wire.stringOrNull("title")?.takeIf { it.isNotBlank() } ?: return null
        val query = listOfNotNull(wire.stringOrNull("artist"), title).joinToString(" ")
        return try {
            findOnYoutube(query)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "finding a room song on YouTube failed; it is skipped here", e)
            null
        }
    }

    // ---- shared ----

    private suspend fun sendQuietly(room: RoomLink, message: JsonObject) {
        try {
            room.send(message)
        } catch (e: ConnectException) {
            log?.log(Logger.Level.INFO, "a room message could not be sent", e)
        }
    }

    private fun isPlaying(): Boolean {
        val prepared = player.status.value.state as? PlaybackState.Prepared ?: return false
        return prepared.playWhenReady && !prepared.ended
    }

    private companion object {
        const val HOST_TICK_MS = 500L
        const val HOST_DRIFT_MS = 1_000L
        const val GUEST_DRIFT_MS = 700L
        const val GUEST_CHECK_MS = 2_000L
        const val SETTLE_MS = 5_000L
        const val SEEK_LEAD_MS = 150L
        const val QUICK_PINGS = 4
        const val QUICK_PING_MS = 1_500L
        const val PING_MS = 60_000L
        const val MAX_ROUND_TRIP_MS = 10_000L
        const val HEARTBEAT_MS = 30_000L
        const val REJOIN_MS = 4 * 60_000L
        const val MEMBER_GONE_MS = 10 * 60_000L
        const val RETRY_AFTER_MS = 10_000L
        const val MAX_EXTRAPOLATE_MS = 2 * HEARTBEAT_MS
        const val ROUND_TRIP_SLACK_MS = 150L
        const val NAME_MAX = 40

        fun now(): Long = Clock.System.now().toEpochMilliseconds()

        fun keyOf(item: PlayableItem): String = when (item) {
            is PlayableItem.YtMedia -> "yt:" + item.videoId
            is PlayableItem.LocalMedia -> item.uri
        }

        /** Tells guests on the same server apart without telling anyone where it is. */
        fun serverTag(account: ServerAccount): String =
            (account.kind.key + "|" + account.mainUrl.ifBlank { account.baseUrl }.trimEnd('/').lowercase()).encodeUtf8().sha256().hex().take(16)
    }
}
