package io.ymusic.ui.playhistory

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import io.ymusic.player.PlayableItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** A playlist whose songs may come from any source: YouTube, a music server, this device, podcasts. */
data class MixedPlaylist(val id: Long, val name: String, val size: Int, val thumbnailUrl: String?)

/** A mixed playlist's songs, with per song the `<server id>/<song id>` it was saved with, null for any other. */
class MixedPlaylistSongs(val name: String, val items: List<PlayableItem>, val serverRefs: List<String?>)

/** Named playlists of songs from any source. Shares the play-history database. */
class MixedPlaylistStore(private val driver: SqlDriver) {
    private val io = playHistoryDispatcher()

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val changes: Flow<Unit> = _changes.asSharedFlow()

    suspend fun create(name: String, items: List<PlayableItem>, serverRefs: List<String?>): Long {
        val now = now()
        val id = withContext(io) {
            driver.execute(
                null,
                "INSERT INTO mixed_playlist(name, items, created_at, updated_at) VALUES (?, ?, ?, ?)",
                4,
            ) {
                bindString(0, name)
                bindString(1, encodeItems(items, serverRefs))
                bindLong(2, now)
                bindLong(3, now)
            }
            driver.executeQuery(
                null,
                "SELECT id FROM mixed_playlist WHERE name = ? AND created_at = ? ORDER BY id DESC LIMIT 1",
                { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0)!! else 0L) },
                2,
            ) {
                bindString(0, name)
                bindLong(1, now)
            }.value
        }
        _changes.tryEmit(Unit)
        return id
    }

    suspend fun playlists(): List<MixedPlaylist> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT id, name, items FROM mixed_playlist ORDER BY updated_at DESC",
            { cursor ->
                val out = mutableListOf<MixedPlaylist>()
                while (cursor.next().value) {
                    val items = decodeItems(cursor.getString(2)!!)
                    out += MixedPlaylist(cursor.getLong(0)!!, cursor.getString(1)!!, items.size, items.firstNotNullOfOrNull { it.displayThumbnailUrl })
                }
                QueryResult.Value(out)
            },
            0,
        ).value
    }

    suspend fun load(id: Long): MixedPlaylistSongs? = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT name, items FROM mixed_playlist WHERE id = ?",
            { cursor ->
                QueryResult.Value(
                    if (cursor.next().value) {
                        val json = cursor.getString(1)!!
                        MixedPlaylistSongs(cursor.getString(0)!!, decodeItems(json), decodeServerRefs(json))
                    } else {
                        null
                    },
                )
            },
            1,
        ) { bindLong(0, id) }.value
    }

    suspend fun rename(id: Long, name: String) = update("UPDATE mixed_playlist SET name = ?, updated_at = ? WHERE id = ?") {
        bindString(0, name)
        bindLong(1, now())
        bindLong(2, id)
    }

    suspend fun setSongs(id: Long, items: List<PlayableItem>, serverRefs: List<String?>) =
        update("UPDATE mixed_playlist SET items = ?, updated_at = ? WHERE id = ?") {
            bindString(0, encodeItems(items, serverRefs))
            bindLong(1, now())
            bindLong(2, id)
        }

    suspend fun append(id: Long, items: List<PlayableItem>, serverRefs: List<String?>) {
        val current = load(id) ?: return
        val currentRefs = current.serverRefs.takeIf { it.size == current.items.size } ?: List(current.items.size) { null }
        setSongs(id, current.items + items, currentRefs + serverRefs)
    }

    suspend fun delete(id: Long) = update("DELETE FROM mixed_playlist WHERE id = ?") { bindLong(0, id) }

    private suspend fun update(sql: String, bind: SqlPreparedStatement.() -> Unit) {
        withContext(io) { driver.execute(null, sql, sql.count { it == '?' }, bind) }
        _changes.tryEmit(Unit)
    }

    @OptIn(ExperimentalTime::class)
    private fun now(): Long = Clock.System.now().toEpochMilliseconds()
}
