package io.ymusic.ui.playhistory

import io.sonora.core.spi.playlists.MixedPlaylist
import io.sonora.core.spi.playlists.MixedPlaylists
import io.ymusic.player.PlayableItem
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** A mixed playlist's songs, with per song the `<server id>/<song id>` it was saved with, null for any other. */
class MixedPlaylistSongs(val name: String, val items: List<PlayableItem>, val serverRefs: List<String?>)

/** The playlists feature's [MixedPlaylists] as queue items, in the play-again queues' stored form. */
class MixedSongPlaylists(private val store: MixedPlaylists) {
    val changes: Flow<Unit> get() = store.changes

    suspend fun create(name: String, items: List<PlayableItem>, serverRefs: List<String?>): Long = store.create(name, entriesOf(items, serverRefs))

    suspend fun playlists(): List<MixedPlaylist> = store.playlists()

    suspend fun load(id: Long): MixedPlaylistSongs? = store.load(id)?.let { loaded ->
        val json = JsonArray(loaded.entries).toString()
        MixedPlaylistSongs(loaded.name, decodeItems(json), decodeServerRefs(json))
    }

    suspend fun rename(id: Long, name: String) = store.rename(id, name)

    suspend fun setSongs(id: Long, items: List<PlayableItem>, serverRefs: List<String?>) = store.setEntries(id, entriesOf(items, serverRefs))

    suspend fun append(id: Long, items: List<PlayableItem>, serverRefs: List<String?>) = store.append(id, entriesOf(items, serverRefs))

    suspend fun delete(id: Long) = store.delete(id)
}

/** [items] as the stored objects a mixed playlist keeps. */
internal fun entriesOf(items: List<PlayableItem>, serverRefs: List<String?>): List<JsonObject> =
    Json.parseToJsonElement(encodeItems(items, serverRefs)).jsonArray.map { it.jsonObject }
