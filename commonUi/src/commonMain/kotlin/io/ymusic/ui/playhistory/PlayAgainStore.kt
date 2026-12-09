package io.ymusic.ui.playhistory

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import io.ymusic.player.PlayableItem
import io.ymusic.ui.localArtUrl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put
import projectcommon.json.bool
import projectcommon.json.doubleOrNull
import projectcommon.json.longOrNull
import projectcommon.json.string
import projectcommon.json.stringOrNull
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * One saved queue in "Play again" (legacy Rewind playlist): where it was left — the item at
 * [queueIndex] of [queueSize], [positionMs] into it — keyed by the queue's [io.ymusic.player.QueueState.queueId].
 * [stripThumbs] is the art of the queue window starting at [stripStart] (around the current item);
 * [sourceToken] is the queue's [io.ymusic.player.QueueSource.resumeToken] (where its playlist continues).
 * [device] names the linked device the queue was played on, null for this one. [label] names what the queue
 * was started from (a playlist, an album, a mix), when that was named; [sources] are where its items come from.
 */
data class PlayAgainSession(
    val queueId: String,
    val title: String,
    val subtitle: String?,
    val thumbnailUrl: String?,
    val queueIndex: Int,
    val queueSize: Int,
    val positionMs: Long,
    val durationMs: Long,
    val stripStart: Int,
    val stripThumbs: List<String?>,
    val sourceToken: String? = null,
    val device: String? = null,
    val label: String? = null,
    val sources: Set<PlayAgainSource> = emptySet(),
    val updatedAt: Long = 0L,
) {
    /** Resumes at the play-head, unless it sits at the item's very start or end. */
    val resumesMidItem: Boolean
        get() = positionMs >= RESUME_EDGE_MS && (durationMs <= 0L || durationMs - positionMs >= RESUME_EDGE_MS)

    companion object {
        private const val RESUME_EDGE_MS = 10_000L
        const val STRIP_BEFORE = 2
        const val STRIP_SIZE = 6

        /** First index of the [STRIP_SIZE] window shown for the item at [index] of [size]. */
        fun stripStart(index: Int, size: Int): Int = (index - STRIP_BEFORE).coerceIn(0, (size - STRIP_SIZE).coerceAtLeast(0))
    }
}

/** Where a saved queue's items come from, for the Play again filter; [key] is stored. */
enum class PlayAgainSource(val key: String) {
    YouTube("yt"),
    Server("server"),
    Device("device"),
    Podcast("podcast"),
    ;

    companion object {
        fun of(key: String): PlayAgainSource? = entries.firstOrNull { it.key == key }
    }
}

/** A saved queue as [PlayAgainStore.load] gives it back: [serverRefs] holds, per item, its `<server id>/<song id>`. */
class SavedQueue(val session: PlayAgainSession, val items: List<PlayableItem>, val serverRefs: List<String?>)

/** Whole queues for "Play again", newest first, capped at [maxSessions]. Shares the play-history database. */
class PlayAgainStore(
    private val driver: SqlDriver,
    private val maxSessions: Int = MAX_SESSIONS,
) {
    private val io = playHistoryDispatcher()

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val changes: Flow<Unit> = _changes.asSharedFlow()

    /**
     * Insert or replace [session] with its queue [items], [serverRefs] naming each one's server song. A session
     * without a label keeps the one already saved: a resumed queue is no longer started from its playlist.
     */
    suspend fun save(session: PlayAgainSession, items: List<PlayableItem>, serverRefs: List<String?> = emptyList()) {
        require(items.size == session.queueSize)
        val itemsJson = encodeItems(items, serverRefs)
        withContext(io) {
            driver.execute(
                null,
                """
                INSERT OR REPLACE INTO play_again(
                    queue_id, title, subtitle, thumbnail_url, queue_index, queue_size, position_ms, duration_ms,
                    strip_start, strip_thumbs, source_token, items, updated_at, label, sources
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                    COALESCE(?, (SELECT label FROM play_again WHERE queue_id = ?)), ?)
                """.trimIndent(),
                16,
            ) {
                bindString(0, session.queueId)
                bindString(1, session.title)
                bindString(2, session.subtitle)
                bindString(3, session.thumbnailUrl)
                bindLong(4, session.queueIndex.toLong())
                bindLong(5, session.queueSize.toLong())
                bindLong(6, session.positionMs)
                bindLong(7, session.durationMs)
                bindLong(8, session.stripStart.toLong())
                bindString(9, encodeThumbs(session.stripThumbs))
                bindString(10, session.sourceToken)
                bindString(11, itemsJson)
                bindLong(12, now())
                bindString(13, session.label)
                bindString(14, session.queueId)
                bindString(15, encodeSources(session.sources))
            }
            trim()
            dropRepeats()
        }
        _changes.tryEmit(Unit)
    }

    /**
     * Keeps one session per list of songs: replaying a playlist from another song makes a new queue of the same
     * songs, and an older queue whose songs a newer one all holds is that list's earlier state. A queue started
     * again from the same named playlist, album or mix replaces the older one too, whatever songs it drew.
     */
    private fun dropRepeats() {
        class Row(val id: String, val keys: Set<String>, val label: String?, val device: String?)
        val rows = driver.executeQuery(
            null,
            "SELECT queue_id, items, label, device_id FROM play_again ORDER BY updated_at DESC",
            { cursor ->
                val out = mutableListOf<Row>()
                while (cursor.next().value) {
                    out += Row(cursor.getString(0)!!, itemKeys(cursor.getString(1)!!), cursor.getString(2), cursor.getString(3))
                }
                QueryResult.Value(out)
            },
            0,
        ).value
        val kept = mutableListOf<Set<String>>()
        val keptLabels = HashSet<Pair<String?, String>>()
        val repeats = mutableListOf<String>()
        for (row in rows) {
            val labelKey = row.label?.let { row.device to it }
            when {
                labelKey != null && labelKey in keptLabels -> repeats += row.id
                kept.any { it.containsAll(row.keys) } -> repeats += row.id
                else -> {
                    kept += row.keys
                    labelKey?.let(keptLabels::add)
                }
            }
        }
        repeats.forEach { id -> driver.execute(null, "DELETE FROM play_again WHERE queue_id = ?", 1) { bindString(0, id) } }
    }

    /** Update the play-head of an already saved queue whose items are unchanged; false when it isn't saved. */
    suspend fun saveProgress(session: PlayAgainSession): Boolean {
        val updated = withContext(io) {
            driver.execute(
                null,
                """
                UPDATE play_again SET
                    title = ?, subtitle = ?, thumbnail_url = ?, queue_index = ?, position_ms = ?, duration_ms = ?,
                    strip_start = ?, strip_thumbs = ?, source_token = ?, updated_at = ?, label = COALESCE(?, label)
                WHERE queue_id = ?
                """.trimIndent(),
                12,
            ) {
                bindString(0, session.title)
                bindString(1, session.subtitle)
                bindString(2, session.thumbnailUrl)
                bindLong(3, session.queueIndex.toLong())
                bindLong(4, session.positionMs)
                bindLong(5, session.durationMs)
                bindLong(6, session.stripStart.toLong())
                bindString(7, encodeThumbs(session.stripThumbs))
                bindString(8, session.sourceToken)
                bindLong(9, now())
                bindString(10, session.label)
                bindString(11, session.queueId)
            }.value
        }
        if (updated == 0L) return false
        _changes.tryEmit(Unit)
        return true
    }

    /** This device's queues saved after [updatedAfter], oldest first, at most [limit]. */
    suspend fun own(updatedAfter: Long, limit: Int): List<OwnSession> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT $SESSION_COLUMNS, items FROM play_again WHERE device_id IS NULL AND updated_at > ? ORDER BY updated_at LIMIT ?",
            { cursor ->
                val out = mutableListOf<OwnSession>()
                while (cursor.next().value) {
                    val session = cursor.toSession()
                    out += OwnSession(session, decodeItems(cursor.getString(ITEMS_COLUMN)!!), session.updatedAt)
                }
                QueryResult.Value(out)
            },
            2,
        ) {
            bindLong(0, updatedAfter)
            bindLong(1, limit.toLong())
        }.value
    }

    /** Keeps [deviceId]'s queues beside this device's, each replacing the copy it sent before. */
    suspend fun import(deviceId: String, deviceName: String, sessions: List<OwnSession>) {
        if (sessions.isEmpty()) return
        withContext(io) {
            sessions.forEach { (session, items, updatedAt) ->
                driver.execute(
                    null,
                    """
                    INSERT OR REPLACE INTO play_again(
                        queue_id, title, subtitle, thumbnail_url, queue_index, queue_size, position_ms, duration_ms,
                        strip_start, strip_thumbs, source_token, items, updated_at, device_id, device_name, label, sources
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    16,
                ) {
                    bindString(0, "$deviceId/${session.queueId}")
                    bindString(1, session.title)
                    bindString(2, session.subtitle)
                    bindString(3, session.thumbnailUrl)
                    bindLong(4, session.queueIndex.toLong())
                    bindLong(5, items.size.toLong())
                    bindLong(6, session.positionMs)
                    bindLong(7, session.durationMs)
                    bindLong(8, session.stripStart.toLong())
                    bindString(9, encodeThumbs(session.stripThumbs))
                    bindString(10, encodeItems(items))
                    bindLong(11, updatedAt)
                    bindString(12, deviceId)
                    bindString(13, deviceName)
                    bindString(14, session.label)
                    bindString(15, encodeSources(session.sources))
                }
            }
            trim()
            dropRepeats()
        }
        _changes.tryEmit(Unit)
    }

    private fun trim() {
        driver.execute(
            null,
            """
            DELETE FROM play_again WHERE queue_id IN (
                SELECT queue_id FROM play_again ORDER BY updated_at DESC LIMIT -1 OFFSET ?
            )
            """.trimIndent(),
            1,
        ) { bindLong(0, maxSessions.toLong()) }
    }

    suspend fun sessions(): List<PlayAgainSession> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT $SESSION_COLUMNS FROM play_again ORDER BY updated_at DESC",
            { cursor ->
                val out = mutableListOf<PlayAgainSession>()
                while (cursor.next().value) out += cursor.toSession()
                QueryResult.Value(out)
            },
            0,
        ).value
    }

    /** The saved session and its queue; null when [queueId] is not (or no longer) saved. */
    suspend fun load(queueId: String): SavedQueue? = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT $SESSION_COLUMNS, items FROM play_again WHERE queue_id = ?",
            { cursor ->
                QueryResult.Value(
                    if (cursor.next().value) {
                        val items = cursor.getString(ITEMS_COLUMN)!!
                        SavedQueue(cursor.toSession(), decodeItems(items), decodeServerRefs(items))
                    } else {
                        null
                    },
                )
            },
            1,
        ) { bindString(0, queueId) }.value
    }

    suspend fun delete(queueId: String) {
        withContext(io) {
            driver.execute(null, "DELETE FROM play_again WHERE queue_id = ?", 1) { bindString(0, queueId) }
        }
        _changes.tryEmit(Unit)
    }

    @OptIn(ExperimentalTime::class)
    private fun now(): Long = Clock.System.now().toEpochMilliseconds()

    companion object {
        const val MAX_SESSIONS = 50
        private const val SESSION_COLUMNS =
            "queue_id, title, subtitle, thumbnail_url, queue_index, queue_size, position_ms, duration_ms, " +
                "strip_start, strip_thumbs, source_token, device_name, label, sources, updated_at"
        private const val ITEMS_COLUMN = 15
    }
}

private fun SqlCursor.toSession() = PlayAgainSession(
    queueId = getString(0)!!,
    title = getString(1)!!,
    subtitle = getString(2),
    thumbnailUrl = getString(3),
    queueIndex = getLong(4)!!.toInt(),
    queueSize = getLong(5)!!.toInt(),
    positionMs = getLong(6)!!,
    durationMs = getLong(7)!!,
    stripStart = getLong(8)!!.toInt(),
    stripThumbs = decodeThumbs(getString(9)!!),
    sourceToken = getString(10),
    device = getString(11),
    label = getString(12),
    sources = decodeSources(getString(13)),
    updatedAt = getLong(14)!!,
)

private fun encodeSources(sources: Set<PlayAgainSource>): String? =
    sources.takeIf { it.isNotEmpty() }?.joinToString(",") { it.key }

/** A row saved before sources were recorded holds null: no source. */
private fun decodeSources(stored: String?): Set<PlayAgainSource> =
    stored?.split(',')?.mapNotNullTo(LinkedHashSet(), PlayAgainSource::of).orEmpty()

/** A queue of this device with its items and when it was last saved, for a linked device to copy. */
data class OwnSession(val session: PlayAgainSession, val items: List<PlayableItem>, val updatedAt: Long)

private fun encodeThumbs(thumbs: List<String?>): String = buildJsonArray { thumbs.forEach { add(JsonPrimitive(it)) } }.toString()

/** A row saved before the strip existed holds an empty string: no tiles. */
private fun decodeThumbs(json: String): List<String?> =
    if (json.isEmpty()) emptyList() else Json.parseToJsonElement(json).jsonArray.map { (it as? JsonPrimitive)?.contentOrNull }

private const val TYPE_LOCAL = "local"
private const val TYPE_YT = "yt"

internal fun encodeItems(items: List<PlayableItem>, serverRefs: List<String?> = emptyList()): String = buildJsonArray {
    items.forEachIndexed { index, item ->
        add(
            buildJsonObject {
                when (item) {
                    is PlayableItem.LocalMedia -> {
                        put("type", TYPE_LOCAL)
                        put("uri", item.uri)
                        serverRefs.getOrNull(index)?.let { put("server", it) }
                        put("mediaId", item.mediaId)
                        put("videoId", item.videoId)
                        put("title", item.title)
                        put("artist", item.artist)
                        put("album", item.album)
                        put("thumbnailUrl", item.thumbnailUrl)
                        put("durationMs", item.durationMs)
                        put("loudnessGainDb", item.loudnessGainDb)
                        put("albumGainDb", item.albumGainDb)
                        put("trackPeak", item.trackPeak)
                        put("albumPeak", item.albumPeak)
                    }
                    is PlayableItem.YtMedia -> {
                        put("type", TYPE_YT)
                        put("videoId", item.videoId)
                        put("title", item.title)
                        put("artist", item.artist)
                        put("channelUrl", item.channelUrl)
                        put("thumbnailUrl", item.thumbnailUrl)
                        put("duration", item.duration)
                        put("durationMs", item.durationMs)
                        put("live", item.live)
                    }
                }
            },
        )
    }
}.toString()

/** One key per song, the same however the queue reached it: a server stream's address changes per queue. */
private fun itemKeys(json: String): Set<String> =
    Json.parseToJsonElement(json).jsonArray.mapTo(HashSet()) { element ->
        val obj = element as JsonObject
        if (obj.string("type") == TYPE_YT) {
            "yt:" + obj.string("videoId")
        } else {
            listOf(obj.stringOrNull("title"), obj.stringOrNull("artist"), obj.stringOrNull("album"), obj.longOrNull("durationMs"))
                .joinToString("|", prefix = "local:")
        }
    }

internal fun decodeItems(json: String): List<PlayableItem> =
    Json.parseToJsonElement(json).jsonArray.map { element ->
        val obj = element as JsonObject
        when (val type = obj.string("type")) {
            TYPE_LOCAL -> PlayableItem.LocalMedia(
                uri = obj.string("uri"),
                mediaId = obj.longOrNull("mediaId"),
                title = obj.stringOrNull("title"),
                artist = obj.stringOrNull("artist"),
                album = obj.stringOrNull("album"),
                thumbnailUrl = obj.stringOrNull("thumbnailUrl") ?: obj.longOrNull("mediaId")?.let(::localArtUrl),
                durationMs = obj.longOrNull("durationMs"),
                loudnessGainDb = obj.doubleOrNull("loudnessGainDb"),
                videoId = obj.stringOrNull("videoId"),
                albumGainDb = obj.doubleOrNull("albumGainDb"),
                trackPeak = obj.doubleOrNull("trackPeak"),
                albumPeak = obj.doubleOrNull("albumPeak"),
            )
            TYPE_YT -> PlayableItem.YtMedia(
                videoId = obj.string("videoId"),
                title = obj.stringOrNull("title"),
                artist = obj.stringOrNull("artist"),
                thumbnailUrl = obj.stringOrNull("thumbnailUrl"),
                duration = obj.stringOrNull("duration"),
                durationMs = obj.longOrNull("durationMs"),
                live = obj.bool("live"),
                channelUrl = obj.stringOrNull("channelUrl"),
            )
            else -> error("Unknown play-again item type $type")
        }
    }

/** Per item of a saved queue, the `<server id>/<song id>` it was saved with; null for any other item. */
internal fun decodeServerRefs(json: String): List<String?> =
    Json.parseToJsonElement(json).jsonArray.map { (it as JsonObject).stringOrNull("server") }
