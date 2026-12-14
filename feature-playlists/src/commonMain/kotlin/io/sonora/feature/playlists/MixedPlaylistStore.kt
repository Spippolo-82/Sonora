package io.sonora.feature.playlists

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import io.sonora.core.spi.playlists.MixedPlaylist
import io.sonora.core.spi.playlists.MixedPlaylistEntries
import io.sonora.core.spi.playlists.MixedPlaylists
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlin.time.Clock

/**
 * The play-history database the app keeps its `mixed_playlist` table in, and the one thread all its work runs on.
 * The app's schema creates and migrates the table.
 */
class PlaylistDatabase(val driver: SqlDriver, val dispatcher: CoroutineDispatcher)

/** Mixed playlists as rows of `mixed_playlist`: `items` holds the songs' stored objects as one JSON array. */
internal class MixedPlaylistStore(
    private val database: PlaylistDatabase,
    private val localArtUrl: (mediaId: Long) -> String,
) : MixedPlaylists {
    private val driver get() = database.driver
    private val io get() = database.dispatcher

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes: Flow<Unit> = _changes.asSharedFlow()

    override suspend fun create(name: String, entries: List<JsonObject>): Long {
        val now = now()
        val id = withContext(io) {
            driver.execute(
                null,
                "INSERT INTO mixed_playlist(name, items, created_at, updated_at) VALUES (?, ?, ?, ?)",
                4,
            ) {
                bindString(0, name)
                bindString(1, encode(entries))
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

    override suspend fun playlists(): List<MixedPlaylist> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT id, name, items FROM mixed_playlist ORDER BY updated_at DESC",
            { cursor ->
                val out = mutableListOf<MixedPlaylist>()
                while (cursor.next().value) {
                    val entries = decode(cursor.getString(2)!!)
                    out += MixedPlaylist(cursor.getLong(0)!!, cursor.getString(1)!!, entries.size, entries.firstNotNullOfOrNull(::thumbnailOf))
                }
                QueryResult.Value(out)
            },
            0,
        ).value
    }

    override suspend fun load(id: Long): MixedPlaylistEntries? = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT name, items FROM mixed_playlist WHERE id = ?",
            { cursor ->
                QueryResult.Value(
                    if (cursor.next().value) MixedPlaylistEntries(cursor.getString(0)!!, decode(cursor.getString(1)!!)) else null,
                )
            },
            1,
        ) { bindLong(0, id) }.value
    }

    override suspend fun rename(id: Long, name: String) = update("UPDATE mixed_playlist SET name = ?, updated_at = ? WHERE id = ?") {
        bindString(0, name)
        bindLong(1, now())
        bindLong(2, id)
    }

    override suspend fun setEntries(id: Long, entries: List<JsonObject>) =
        update("UPDATE mixed_playlist SET items = ?, updated_at = ? WHERE id = ?") {
            bindString(0, encode(entries))
            bindLong(1, now())
            bindLong(2, id)
        }

    override suspend fun append(id: Long, entries: List<JsonObject>) {
        val current = load(id) ?: return
        setEntries(id, current.entries + entries)
    }

    override suspend fun delete(id: Long) = update("DELETE FROM mixed_playlist WHERE id = ?") { bindLong(0, id) }

    private suspend fun update(sql: String, bind: SqlPreparedStatement.() -> Unit) {
        withContext(io) { driver.execute(null, sql, sql.count { it == '?' }, bind) }
        _changes.tryEmit(Unit)
    }

    /** A device song saved without artwork shows the library's art for its id. */
    private fun thumbnailOf(entry: JsonObject): String? =
        entry.string("thumbnailUrl") ?: entry.takeIf { it.string("type") == TYPE_LOCAL }?.long("mediaId")?.let(localArtUrl)

    private fun now(): Long = Clock.System.now().toEpochMilliseconds()

    private companion object {
        const val TYPE_LOCAL = "local"

        fun encode(entries: List<JsonObject>): String = JsonArray(entries).toString()

        fun decode(json: String): List<JsonObject> = Json.parseToJsonElement(json).jsonArray.map { it.jsonObject }

        fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

        fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    }
}
