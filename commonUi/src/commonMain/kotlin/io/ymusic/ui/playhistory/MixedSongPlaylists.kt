package io.ymusic.ui.playhistory

import io.sonora.core.spi.playlists.MixedPlaylist
import io.sonora.core.spi.playlists.MixedPlaylists
import io.sonora.core.spi.playlists.WantedSong
import io.ymusic.player.PlayableItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * A mixed playlist's playable songs, with per song the `<server id>/<song id>` it was saved with, null for any other.
 * [rows] is the whole playlist, with the songs no source had when it was imported in their places.
 */
class MixedPlaylistSongs(
    val name: String,
    val items: List<PlayableItem>,
    val serverRefs: List<String?>,
    val rows: List<MixedRow> = emptyList(),
) {
    val missing: List<WantedSong> get() = rows.mapNotNull { (it as? MixedRow.Missing)?.song }
}

/** One place in a mixed playlist; [entry] is its stored form. */
sealed interface MixedRow {
    val entry: JsonObject

    /** The song at [index] of the playable ones. */
    class Song(override val entry: JsonObject, val index: Int) : MixedRow

    class Missing(override val entry: JsonObject, val song: WantedSong) : MixedRow
}

/** The playlists feature's [MixedPlaylists] as queue items, in the play-again queues' stored form. */
class MixedSongPlaylists(private val store: MixedPlaylists) {
    /** Every change reads the playlist before writing it back whole. */
    private val writes = Mutex()

    val changes: Flow<Unit> get() = store.changes

    suspend fun create(name: String, items: List<PlayableItem>, serverRefs: List<String?>): Long = store.create(name, entriesOf(items, serverRefs))

    suspend fun createOf(name: String, entries: List<JsonObject>): Long = store.create(name, entries)

    suspend fun playlists(): List<MixedPlaylist> = store.playlists()

    suspend fun load(id: Long): MixedPlaylistSongs? = store.load(id)?.let { loaded ->
        val json = JsonArray(loaded.entries.filter { missingSongOf(it) == null }).toString()
        var playable = 0
        val rows = loaded.entries.map { entry -> missingSongOf(entry)?.let { MixedRow.Missing(entry, it) } ?: MixedRow.Song(entry, playable++) }
        MixedPlaylistSongs(loaded.name, decodeItems(json), decodeServerRefs(json), rows)
    }

    suspend fun rename(id: Long, name: String) = store.rename(id, name)

    suspend fun setEntries(id: Long, entries: List<JsonObject>) = writes.withLock { store.setEntries(id, entries) }

    suspend fun append(id: Long, items: List<PlayableItem>, serverRefs: List<String?>) = writes.withLock { store.append(id, entriesOf(items, serverRefs)) }

    /** Takes [row] out, wherever it has moved from [position] since it was read. */
    suspend fun remove(id: Long, position: Int, row: MixedRow) = change(id) { entries ->
        val at = if (entries.getOrNull(position) == row.entry) position else entries.indexOf(row.entry)
        if (at < 0) entries else entries.filterIndexed { index, _ -> index != at }
    }

    /** Puts each found song in the place of the missing one it answers; [found] holds their stored forms. */
    suspend fun fill(id: Long, found: Map<WantedSong, JsonObject>) = change(id) { entries -> entries.map { entry -> missingSongOf(entry)?.let(found::get) ?: entry } }

    suspend fun delete(id: Long) = store.delete(id)

    private suspend fun change(id: Long, edit: (List<JsonObject>) -> List<JsonObject>) = writes.withLock {
        val before = store.load(id)?.entries ?: return@withLock
        val after = edit(before)
        if (after != before) store.setEntries(id, after)
    }
}

/** [items] as the stored objects a mixed playlist keeps. */
internal fun entriesOf(items: List<PlayableItem>, serverRefs: List<String?>): List<JsonObject> =
    Json.parseToJsonElement(encodeItems(items, serverRefs)).jsonArray.map { it.jsonObject }

private const val TYPE_MISSING = "missing"

/** The stored form of a song no source has: what is known of it, to look for it again. */
internal fun missingEntry(song: WantedSong): JsonObject = JsonObject(
    mapOf(
        "type" to JsonPrimitive(TYPE_MISSING),
        "title" to JsonPrimitive(song.title),
        "artist" to JsonPrimitive(song.artist),
        "album" to JsonPrimitive(song.album),
        "durationMs" to JsonPrimitive(song.durationMs),
    ),
)

private fun missingSongOf(entry: JsonObject): WantedSong? {
    fun value(key: String) = entry[key] as? JsonPrimitive
    if (value("type")?.contentOrNull != TYPE_MISSING) return null
    return WantedSong(value("title")?.contentOrNull.orEmpty(), value("artist")?.contentOrNull.orEmpty(), value("album")?.contentOrNull, value("durationMs")?.longOrNull)
}
