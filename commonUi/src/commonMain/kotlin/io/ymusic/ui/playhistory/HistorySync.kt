package io.ymusic.ui.playhistory

import io.sonora.core.playback.HandoffWire.decode
import io.sonora.core.playback.HandoffWire.encode
import io.sonora.core.playback.HandoffWire.travels
import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectFeature
import io.sonora.core.spi.ConnectPeer
import io.sonora.core.spi.FeatureRegistry
import io.ymusic.player.PlayableItem
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import projectcommon.json.boolOrNull
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull
import kotlin.time.Clock

/**
 * Copies the listen log and "Play again" between linked devices, so the listening overview and Play again show
 * every device's listening. Each device pulls what a linked device played itself, never what that one copied.
 * Only what can play on another device keeps its item: files of the device that played them don't travel.
 * It runs while Sonora Connect is installed in [features].
 */
class HistorySync(
    private val features: FeatureRegistry,
    private val history: PlayHistoryStore,
    private val settings: SettingsStore,
    scope: CoroutineScope,
    log: Logger?,
) {
    private val log = log?.fork("history-sync")
    private val mutex = Mutex()
    private val lastPull = mutableMapOf<String, Long>()

    val enabled: StateFlow<Boolean> = settings.boolean(ENABLED, true)

    init {
        scope.launch {
            features.observe<ConnectFeature>().collectLatest { connect -> if (connect != null) run(connect) }
        }
    }

    private suspend fun run(connect: ConnectFeature) {
        connect.handle(LISTENS) { _, message -> serveListens(message) }
        connect.handle(AGAIN) { _, message -> serveAgain(message) }
        val ticks = flow {
            while (true) {
                emit(Unit)
                delay(PULL_EVERY_MS)
            }
        }
        combine(enabled, connect.peers, ticks) { on, peers, _ -> if (on) peers else emptyList() }
            .collect { peers -> peers.filter { it.paired && it.online }.forEach { pull(connect, it, force = false) } }
    }

    suspend fun setEnabled(on: Boolean) {
        settings.putBoolean(ENABLED, on)
    }

    /** Pulls from every linked device online now, however recently it was pulled. */
    suspend fun pullNow() {
        if (!enabled.value) return
        val connect = features.get<ConnectFeature>() ?: return
        connect.peers.value.filter { it.paired && it.online }.forEach { pull(connect, it, force = true) }
    }

    private suspend fun pull(connect: ConnectFeature, peer: ConnectPeer, force: Boolean) {
        mutex.withLock {
            val now = Clock.System.now().toEpochMilliseconds()
            if (!force && now - (lastPull[peer.id] ?: 0L) < PULL_EVERY_MS) return
            lastPull[peer.id] = now
            val budget = if (peer.remote) RELAY_BUDGET else LAN_BUDGET
            val peerLog = log?.fork("pull", mapOf("peer" to peer.id))
            try {
                pullListens(connect, peer, budget)
                pullAgain(connect, peer, budget)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ConnectException) {
                peerLog?.log(Logger.Level.INFO, "a linked device's history could not be copied; the next pull tries again", e)
            }
        }
    }

    private suspend fun pullListens(connect: ConnectFeature, peer: ConnectPeer, budget: Int) {
        val key = "$LISTENS_CURSOR.${peer.id}"
        var after = settings.string(key, "0").value.toLongOrNull() ?: 0L
        repeat(MAX_PAGES) {
            val page = connect.request(peer.id, buildJsonObject { put("t", LISTENS); put("after", after); put("budget", budget) })
            val listens = page.objects("listens").mapNotNull(::decodeListen)
            history.listens.import(peer.id, peer.name, listens)
            listens.maxOfOrNull { it.id }?.let { after = it; settings.putString(key, it.toString()) }
            if (page.boolOrNull("more") != true || listens.isEmpty()) return
        }
    }

    private suspend fun pullAgain(connect: ConnectFeature, peer: ConnectPeer, budget: Int) {
        val key = "$AGAIN_CURSOR.${peer.id}"
        var after = settings.string(key, "0").value.toLongOrNull() ?: 0L
        repeat(MAX_PAGES) {
            val page = connect.request(peer.id, buildJsonObject { put("t", AGAIN); put("after", after); put("budget", budget) })
            val sessions = page.objects("sessions").mapNotNull(::decodeSession)
            history.playAgain.import(peer.id, peer.name, sessions.filter { it.items.isNotEmpty() })
            sessions.maxOfOrNull { it.updatedAt }?.let { after = it; settings.putString(key, it.toString()) }
            if (page.boolOrNull("more") != true || sessions.isEmpty()) return
        }
    }

    private suspend fun serveListens(message: JsonObject): JsonObject {
        if (!enabled.value) throw ConnectException(ConnectException.Reason.Refused, "history sync is off here")
        val budget = (message.intOrNull("budget") ?: RELAY_BUDGET).coerceIn(MIN_BUDGET, LAN_BUDGET)
        val settledBefore = Clock.System.now().toEpochMilliseconds() - SETTLED_AFTER_MS
        val rows = history.listens.own(message.longOrNull("after") ?: 0L, PAGE_ROWS, settledBefore)
        val (encoded, more) = fit(rows.map(::encodeListen), budget)
        return buildJsonObject {
            put("listens", JsonArray(encoded))
            put("more", more || rows.size == PAGE_ROWS)
        }
    }

    private suspend fun serveAgain(message: JsonObject): JsonObject {
        if (!enabled.value) throw ConnectException(ConnectException.Reason.Refused, "history sync is off here")
        val budget = (message.intOrNull("budget") ?: RELAY_BUDGET).coerceIn(MIN_BUDGET, LAN_BUDGET)
        val sessions = history.playAgain.own(message.longOrNull("after") ?: 0L, PAGE_SESSIONS)
        val (encoded, more) = fit(sessions.map { encodeSession(it, budget) }, budget)
        return buildJsonObject {
            put("sessions", JsonArray(encoded))
            put("more", more || sessions.size == PAGE_SESSIONS)
        }
    }

    /** The leading [entries] that fit [budget] characters, at least one; true when some were left out. */
    private fun fit(entries: List<JsonObject>, budget: Int): Pair<List<JsonObject>, Boolean> {
        var used = 0
        val out = mutableListOf<JsonObject>()
        for (entry in entries) {
            used += entry.toString().length
            if (out.isNotEmpty() && used > budget) return out to true
            out += entry
        }
        return out to false
    }

    private fun encodeListen(own: OwnListen): JsonObject = buildJsonObject {
        val listen = own.listen
        put("id", own.id)
        put("at", listen.at)
        put("ms", listen.listenedMs)
        put("kind", listen.kind.key)
        put("title", listen.title)
        listen.artist?.let { put("artist", it) }
        listen.album?.let { put("album", it) }
        listen.art?.takeIf(::isWebUrl)?.let { put("art", it) }
        listen.item?.takeIf(::travels)?.let { item -> put("item", buildJsonObject { encode(item) }) }
    }

    private fun decodeListen(o: JsonObject): OwnListen? {
        val id = o.longOrNull("id") ?: return null
        val kind = o.stringOrNull("kind")?.let(ListenKind::of) ?: return null
        val listen = Listen(
            at = o.longOrNull("at") ?: return null,
            listenedMs = o.longOrNull("ms") ?: 0L,
            kind = kind,
            title = o.stringOrNull("title") ?: return null,
            artist = o.stringOrNull("artist"),
            album = o.stringOrNull("album"),
            art = o.stringOrNull("art")?.takeIf(::isWebUrl),
            item = (o["item"] as? JsonObject)?.let(::decode),
        )
        return OwnListen(id, listen)
    }

    /** The queue around its current item, as much of it as plays elsewhere and fits a share of [budget]. */
    private fun encodeSession(own: OwnSession, budget: Int): JsonObject {
        val session = own.session
        val current = own.items.getOrNull(session.queueIndex)?.takeIf(::travels)
        val travelling = own.items.filter(::travels)
        val index = current?.let { travelling.indexOf(it) } ?: -1
        val itemCap = (budget / ITEM_CHARS).coerceIn(1, MAX_ITEMS)
        val from = (index - itemCap / 2).coerceIn(0, (travelling.size - itemCap).coerceAtLeast(0))
        val items = if (index < 0) emptyList() else travelling.subList(from, (from + itemCap).coerceAtMost(travelling.size))
        return buildJsonObject {
            put("updated", own.updatedAt)
            if (items.isEmpty()) return@buildJsonObject
            put("queueId", session.queueId)
            put("title", session.title)
            session.subtitle?.let { put("subtitle", it) }
            session.label?.let { put("label", it) }
            session.thumbnailUrl?.takeIf(::isWebUrl)?.let { put("thumb", it) }
            put("index", index - from)
            put("position", session.positionMs)
            put("duration", session.durationMs)
            putJsonArray("items") { items.forEach { item -> addJsonObject { encode(item) } } }
        }
    }

    /** A session whose queue can't play here still moves the cursor past it. */
    private fun decodeSession(o: JsonObject): OwnSession? {
        val updated = o.longOrNull("updated") ?: return null
        val items = o.objects("items").mapNotNull(::decode)
        val queueId = o.stringOrNull("queueId")
        if (items.isEmpty() || queueId == null) return OwnSession(SKIPPED, emptyList(), updated)
        val index = (o.intOrNull("index") ?: 0).coerceIn(0, items.lastIndex)
        val start = PlayAgainSession.stripStart(index, items.size)
        val session = PlayAgainSession(
            queueId = queueId,
            title = o.stringOrNull("title") ?: items[index].displayTitle,
            subtitle = o.stringOrNull("subtitle"),
            thumbnailUrl = o.stringOrNull("thumb")?.takeIf(::isWebUrl) ?: items[index].webThumb(),
            queueIndex = index,
            queueSize = items.size,
            positionMs = o.longOrNull("position") ?: 0L,
            durationMs = o.longOrNull("duration") ?: 0L,
            stripStart = start,
            stripThumbs = items.drop(start).take(PlayAgainSession.STRIP_SIZE).map { it.webThumb() },
            label = o.stringOrNull("label"),
        )
        return OwnSession(session, items, updated)
    }

    private fun PlayableItem.webThumb(): String? = displayThumbnailUrl?.takeIf(::isWebUrl)

    private companion object {
        const val ENABLED = "connect.syncHistory"
        const val LISTENS = "listens"
        const val AGAIN = "playAgain"
        const val LISTENS_CURSOR = "connect.syncHistory.listens"
        const val AGAIN_CURSOR = "connect.syncHistory.playAgain"
        const val PULL_EVERY_MS = 10 * 60_000L
        const val SETTLED_AFTER_MS = 6 * 60 * 60_000L
        const val PAGE_ROWS = 500
        const val PAGE_SESSIONS = 20
        const val MAX_PAGES = 200
        const val MAX_ITEMS = 200
        const val ITEM_CHARS = 400
        const val RELAY_BUDGET = 40_000
        const val LAN_BUDGET = 1_000_000
        const val MIN_BUDGET = 4_000
        val SKIPPED = PlayAgainSession("", "", null, null, 0, 0, 0, 0, 0, emptyList())

        fun isWebUrl(url: String): Boolean = url.startsWith("https://") || url.startsWith("http://")
    }
}
