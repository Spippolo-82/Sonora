package io.ymusic.ui.playhistory

import app.cash.sqldelight.db.QueryResult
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

/** One listen: started at [at] (epoch ms), heard for [listenedMs]; [item] plays it again when it could be saved. */
data class Listen(
    val at: Long,
    val listenedMs: Long,
    val kind: ListenKind,
    val title: String,
    val artist: String?,
    val album: String?,
    val art: String?,
    val item: PlayableItem?,
)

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

    /** The listens started in [fromMs] until [untilMs] (exclusive), oldest first. */
    suspend fun between(fromMs: Long, untilMs: Long): List<Listen> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT at, listened_ms, kind, title, artist, album, art, item FROM listen_log WHERE at >= ? AND at < ? ORDER BY at",
            { cursor ->
                val out = mutableListOf<Listen>()
                while (cursor.next().value) {
                    val kind = ListenKind.of(cursor.getString(2)!!) ?: continue
                    out += Listen(
                        at = cursor.getLong(0)!!,
                        listenedMs = cursor.getLong(1)!!,
                        kind = kind,
                        title = cursor.getString(3)!!,
                        artist = cursor.getString(4),
                        album = cursor.getString(5),
                        art = cursor.getString(6),
                        item = cursor.getString(7)?.let { decodeItems(it).firstOrNull() },
                    )
                }
                QueryResult.Value(out)
            },
            2,
        ) {
            bindLong(0, fromMs)
            bindLong(1, untilMs)
        }.value
    }

    /** When the first listen was logged, or null with none yet. */
    suspend fun firstAt(): Long? = withContext(io) {
        driver.executeQuery(null, "SELECT MIN(at) FROM listen_log", { cursor ->
            cursor.next()
            QueryResult.Value(cursor.getLong(0))
        }, 0).value
    }
}
