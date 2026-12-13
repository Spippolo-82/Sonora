package io.ymusic.ui.playhistory

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import io.ymusic.player.PlayableItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext

/** Where a listen came from. [key] is stored: fixed, never renamed. */
enum class ListenKind(val key: String) {
    Server("server"),
    Local("local"),
    YouTube("youtube"),
    Podcast("podcast"),
    ;

    companion object {
        fun of(key: String): ListenKind? = entries.firstOrNull { it.key == key }
    }
}

/**
 * One listen: started at [at] (epoch ms), heard for [listenedMs]; [item] plays it again when it could be saved.
 * [device] names the linked device it was heard on, null for this one.
 */
data class Listen(
    val at: Long,
    val listenedMs: Long,
    val kind: ListenKind,
    val title: String,
    val artist: String?,
    val album: String?,
    val art: String?,
    val item: PlayableItem?,
    val device: String? = null,
)

/** A listen of this device as its log numbers it, for a linked device to copy. */
class OwnListen(val id: Long, val listen: Listen)

/** The listen log behind the listening overview: one row per listen, kept for good. */
class ListenLog(private val driver: SqlDriver) {
    private val io = playHistoryDispatcher()

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val changes: Flow<Unit> = _changes.asSharedFlow()

    /** Adds [listen] and returns its row id, for [updateListened]. */
    suspend fun add(listen: Listen): Long = withContext(io) {
        driver.execute(
            null,
            "INSERT INTO listen_log(at, listened_ms, kind, title, artist, album, art, item) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            8,
        ) {
            bindLong(0, listen.at)
            bindLong(1, listen.listenedMs)
            bindString(2, listen.kind.key)
            bindString(3, listen.title)
            bindString(4, listen.artist)
            bindString(5, listen.album)
            bindString(6, listen.art)
            bindString(7, listen.item?.let { encodeItems(listOf(it)) })
        }
        driver.executeQuery(null, "SELECT last_insert_rowid()", { cursor ->
            cursor.next()
            QueryResult.Value(cursor.getLong(0)!!)
        }, 0).value
    }.also { _changes.tryEmit(Unit) }

    suspend fun updateListened(id: Long, listenedMs: Long) {
        withContext(io) {
            driver.execute(null, "UPDATE listen_log SET listened_ms = ? WHERE id = ?", 2) {
                bindLong(0, listenedMs)
                bindLong(1, id)
            }
        }
        _changes.tryEmit(Unit)
    }

    /** Time heard and last listen of every song of [kind], keyed by [titleKey] of its artist and title. */
    suspend fun titleStats(kind: ListenKind): Map<String, LocalPlayStat> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT coalesce(artist, ''), title, SUM(listened_ms), MAX(at) FROM listen_log WHERE kind = ? GROUP BY lower(coalesce(artist, '')), lower(title)",
            { cursor ->
                val out = HashMap<String, LocalPlayStat>()
                while (cursor.next().value) {
                    out[titleKey(cursor.getString(0), cursor.getString(1).orEmpty())] = LocalPlayStat(cursor.getLong(2) ?: 0L, cursor.getLong(3) ?: 0L)
                }
                QueryResult.Value(out)
            },
            1,
        ) { bindString(0, kind.key) }.value
    }

    /** Every song of [kind] heard and saved with its item, once, as its first listen. */
    suspend fun heard(kind: ListenKind): List<Listen> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT $COLUMNS, MIN(at) FROM listen_log WHERE kind = ? AND item IS NOT NULL GROUP BY lower(coalesce(artist, '')), lower(title)",
            { cursor ->
                val out = mutableListOf<Listen>()
                while (cursor.next().value) cursor.toListen()?.let { out += it }
                QueryResult.Value(out)
            },
            1,
        ) { bindString(0, kind.key) }.value
    }

    /** The listens started in [fromMs] until [untilMs] (exclusive), oldest first. */
    suspend fun between(fromMs: Long, untilMs: Long): List<Listen> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT $COLUMNS FROM listen_log WHERE at >= ? AND at < ? ORDER BY at",
            { cursor ->
                val out = mutableListOf<Listen>()
                while (cursor.next().value) cursor.toListen()?.let { out += it }
                QueryResult.Value(out)
            },
            2,
        ) {
            bindLong(0, fromMs)
            bindLong(1, untilMs)
        }.value
    }

    /**
     * This device's listens after row [afterId], oldest first, at most [limit]. The newest stays out while it
     * may still be playing, so a copy never misses its final length.
     */
    suspend fun own(afterId: Long, limit: Int, settledBefore: Long): List<OwnListen> = withContext(io) {
        driver.executeQuery(
            null,
            """
            SELECT $COLUMNS, id FROM listen_log
            WHERE device_id IS NULL AND id > ?
                AND (id < (SELECT MAX(id) FROM listen_log WHERE device_id IS NULL) OR at < ?)
            ORDER BY id LIMIT ?
            """.trimIndent(),
            { cursor ->
                val out = mutableListOf<OwnListen>()
                while (cursor.next().value) cursor.toListen()?.let { out += OwnListen(cursor.getLong(9)!!, it) }
                QueryResult.Value(out)
            },
            3,
        ) {
            bindLong(0, afterId)
            bindLong(1, settledBefore)
            bindLong(2, limit.toLong())
        }.value
    }

    /** Keeps the listens [deviceId] logged; one it already sent (same row id there) is skipped. */
    suspend fun import(deviceId: String, deviceName: String, listens: List<OwnListen>) {
        if (listens.isEmpty()) return
        withContext(io) {
            driver.execute(null, "BEGIN", 0)
            try {
                listens.forEach { insertRemote(deviceId, deviceName, it.id, it.listen) }
                driver.execute(null, "COMMIT", 0)
            } catch (e: Throwable) {
                driver.execute(null, "ROLLBACK", 0)
                throw e
            }
        }
        _changes.tryEmit(Unit)
    }

    private fun insertRemote(deviceId: String, deviceName: String, remoteId: Long, listen: Listen) {
        driver.execute(
            null,
            """
            INSERT OR IGNORE INTO listen_log(at, listened_ms, kind, title, artist, album, art, item, device_id, device_name, remote_id)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            11,
        ) {
            bindLong(0, listen.at)
            bindLong(1, listen.listenedMs)
            bindString(2, listen.kind.key)
            bindString(3, listen.title)
            bindString(4, listen.artist)
            bindString(5, listen.album)
            bindString(6, listen.art)
            bindString(7, listen.item?.let { encodeItems(listOf(it)) })
            bindString(8, deviceId)
            bindString(9, deviceName)
            bindLong(10, remoteId)
        }
    }

    /** When the first listen was logged, or null with none yet. */
    suspend fun firstAt(): Long? = withContext(io) {
        driver.executeQuery(null, "SELECT MIN(at) FROM listen_log", { cursor ->
            cursor.next()
            QueryResult.Value(cursor.getLong(0))
        }, 0).value
    }
}

private const val COLUMNS = "at, listened_ms, kind, title, artist, album, art, item, device_name"

private fun SqlCursor.toListen(): Listen? {
    val kind = ListenKind.of(getString(2)!!) ?: return null
    return Listen(
        at = getLong(0)!!,
        listenedMs = getLong(1)!!,
        kind = kind,
        title = getString(3)!!,
        artist = getString(4),
        album = getString(5),
        art = getString(6),
        item = getString(7)?.let { decodeItems(it).firstOrNull() },
        device = getString(8),
    )
}

/** The key [ListenLog.titleStats] files a song under. */
fun titleKey(artist: String?, title: String): String = "${artist.orEmpty().lowercase()}|${title.lowercase()}"
