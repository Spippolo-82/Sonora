package io.ymusic.ui.files

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import io.ymusic.ui.playhistory.playHistoryDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.doubleOrNull
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.stringOrNull

/** One music file of a network folder as the index keeps it; [cover] is a picture file beside it, when there is one. */
data class IndexedTrack(
    val path: String,
    val size: Long,
    val modified: Long,
    val addedAt: Long,
    val tags: FileTags,
    val cover: String? = null,
    val starred: Boolean = false,
    val rating: Int = 0,
)

data class FolderPlaylist(val id: String, val name: String, val paths: List<String>, val updatedAt: Long)

/** The tags of every music file in the user's network folders, read once and kept up to date by [FolderScanner]. */
class FolderIndex(private val driver: SqlDriver) {
    private val io = playHistoryDispatcher()

    suspend fun tracks(accountId: String): List<IndexedTrack> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT path, size, modified, added_at, tags, starred, rating FROM folder_track WHERE account_id = ?",
            { cursor ->
                val out = ArrayList<IndexedTrack>()
                while (cursor.next().value) {
                    val tags = json.parseToJsonElement(cursor.getString(4)!!) as JsonObject
                    out += IndexedTrack(
                        path = cursor.getString(0)!!,
                        size = cursor.getLong(1)!!,
                        modified = cursor.getLong(2)!!,
                        addedAt = cursor.getLong(3)!!,
                        tags = tagsOf(tags),
                        cover = tags.stringOrNull("cover"),
                        starred = cursor.getLong(5) == 1L,
                        rating = cursor.getLong(6)!!.toInt(),
                    )
                }
                QueryResult.Value(out)
            },
            1,
        ) { bindString(0, accountId) }.value
    }

    /** Writes [tracks] and takes out [removed], in one transaction. */
    suspend fun update(accountId: String, tracks: List<IndexedTrack>, removed: Collection<String>): Unit = withContext(io) {
        driver.execute(null, "BEGIN", 0)
        try {
            for (path in removed) {
                driver.execute(null, "DELETE FROM folder_track WHERE account_id = ? AND path = ?", 2) {
                    bindString(0, accountId)
                    bindString(1, path)
                }
            }
            for (t in tracks) {
                val tags = encode(t).toString()
                driver.execute(
                    null,
                    "INSERT OR IGNORE INTO folder_track(account_id, path, size, modified, added_at, tags) VALUES (?, ?, ?, ?, ?, ?)",
                    6,
                ) {
                    bindString(0, accountId)
                    bindString(1, t.path)
                    bindLong(2, t.size)
                    bindLong(3, t.modified)
                    bindLong(4, t.addedAt)
                    bindString(5, tags)
                }
                driver.execute(null, "UPDATE folder_track SET size = ?, modified = ?, tags = ? WHERE account_id = ? AND path = ?", 5) {
                    bindLong(0, t.size)
                    bindLong(1, t.modified)
                    bindString(2, tags)
                    bindString(3, accountId)
                    bindString(4, t.path)
                }
            }
            driver.execute(null, "COMMIT", 0)
        } catch (e: Throwable) {
            driver.execute(null, "ROLLBACK", 0)
            throw e
        }
    }

    suspend fun setMark(accountId: String, path: String, starred: Boolean, rating: Int): Unit = withContext(io) {
        driver.execute(null, "UPDATE folder_track SET starred = ?, rating = ? WHERE account_id = ? AND path = ?", 4) {
            bindLong(0, if (starred) 1 else 0)
            bindLong(1, rating.toLong())
            bindString(2, accountId)
            bindString(3, path)
        }
    }

    /** Forgets everything of the account: its tracks and its playlists. */
    suspend fun removeAccount(accountId: String): Unit = withContext(io) {
        driver.execute(null, "DELETE FROM folder_track WHERE account_id = ?", 1) { bindString(0, accountId) }
        driver.execute(null, "DELETE FROM folder_playlist WHERE account_id = ?", 1) { bindString(0, accountId) }
    }

    suspend fun playlists(accountId: String): List<FolderPlaylist> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT id, name, paths, updated_at FROM folder_playlist WHERE account_id = ? ORDER BY name COLLATE NOCASE",
            { cursor ->
                val out = ArrayList<FolderPlaylist>()
                while (cursor.next().value) {
                    val paths = cursor.getString(2)!!.split('\n').filter { it.isNotEmpty() }
                    out += FolderPlaylist(cursor.getString(0)!!, cursor.getString(1)!!, paths, cursor.getLong(3)!!)
                }
                QueryResult.Value(out)
            },
            1,
        ) { bindString(0, accountId) }.value
    }

    suspend fun savePlaylist(accountId: String, playlist: FolderPlaylist): Unit = withContext(io) {
        driver.execute(null, "INSERT OR REPLACE INTO folder_playlist(account_id, id, name, paths, updated_at) VALUES (?, ?, ?, ?, ?)", 5) {
            bindString(0, accountId)
            bindString(1, playlist.id)
            bindString(2, playlist.name)
            bindString(3, playlist.paths.joinToString("\n"))
            bindLong(4, playlist.updatedAt)
        }
    }

    suspend fun deletePlaylist(accountId: String, id: String): Unit = withContext(io) {
        driver.execute(null, "DELETE FROM folder_playlist WHERE account_id = ? AND id = ?", 2) {
            bindString(0, accountId)
            bindString(1, id)
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        fun encode(t: IndexedTrack): JsonObject = buildJsonObject {
            val g = t.tags
            g.title?.let { put("title", it) }
            g.artist?.let { put("artist", it) }
            g.album?.let { put("album", it) }
            g.albumArtist?.let { put("albumArtist", it) }
            g.genre?.let { put("genre", it) }
            g.track?.let { put("track", it) }
            g.disc?.let { put("disc", it) }
            g.year?.let { put("year", it) }
            g.durationMs?.let { put("durationMs", it) }
            g.gainDb?.let { put("gain", it) }
            g.albumGainDb?.let { put("albumGain", it) }
            g.trackPeak?.let { put("peak", it) }
            g.albumPeak?.let { put("albumPeak", it) }
            g.picture?.let {
                put("picOffset", it.offset)
                put("picLength", it.length)
                it.mimeType?.let { m -> put("picMime", m) }
            }
            t.cover?.let { put("cover", it) }
        }

        fun tagsOf(o: JsonObject) = FileTags(
            title = o.stringOrNull("title"),
            artist = o.stringOrNull("artist"),
            album = o.stringOrNull("album"),
            albumArtist = o.stringOrNull("albumArtist"),
            genre = o.stringOrNull("genre"),
            track = o.intOrNull("track"),
            disc = o.intOrNull("disc"),
            year = o.intOrNull("year"),
            durationMs = o.longOrNull("durationMs"),
            gainDb = o.doubleOrNull("gain"),
            albumGainDb = o.doubleOrNull("albumGain"),
            trackPeak = o.doubleOrNull("peak"),
            albumPeak = o.doubleOrNull("albumPeak"),
            picture = o.longOrNull("picOffset")?.let { offset ->
                EmbeddedPicture(offset, o.intOrNull("picLength") ?: 0, o.stringOrNull("picMime"))
            },
        )
    }
}
