package io.sonora.feature.playlists.files

import io.sonora.core.spi.playlists.ImportedPlaylist
import io.sonora.core.spi.playlists.UnknownPlaylistFileException
import io.sonora.core.spi.playlists.WantedSong
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Spotify's `Playlist*.json` (`playlists[].items[].track`) and `YourLibrary.json` (`tracks[]`), or another service's
 * list of songs under the usual names.
 */
internal fun parseJsonPlaylists(text: String, name: String?): List<ImportedPlaylist> {
    val root = try {
        Json.parseToJsonElement(text)
    } catch (e: SerializationException) {
        throw UnknownPlaylistFileException("not valid JSON", e)
    }
    if (root is JsonArray) {
        val songs = songsOf(root)
        return if (songs.isNotEmpty()) listOf(ImportedPlaylist(name, songs)) else root.objects().flatMap { playlistOf(it, name = null) }
    }
    val file = root as? JsonObject ?: throw UnknownPlaylistFileException("the JSON root is not a list or an object")
    file["playlists"]?.let { lists -> return lists.objects().flatMap { playlistOf(it, name = null) } }
    // The saved songs come with the saved albums and artists, which a playlist's own object never has.
    if ("albums" in file && "tracks" in file) return listOf(ImportedPlaylist(null, songsOf(file["tracks"]), liked = true))
    return playlistOf(file, name)
}

private fun playlistOf(list: JsonObject, name: String?): List<ImportedPlaylist> {
    val songs = SONG_LISTS.firstNotNullOfOrNull { key -> songsOf(list[key]).takeIf { it.isNotEmpty() } } ?: return emptyList()
    return listOf(ImportedPlaylist(list.text("name", "title") ?: name, songs))
}

/** Podcast episodes among the songs have no `track` and are left out. */
private fun songsOf(list: JsonElement?): List<WantedSong> = list.objects().mapNotNull { entry ->
    val song = when {
        entry["track"] is JsonObject -> entry["track"] as JsonObject
        entry["localTrack"] is JsonObject -> entry["localTrack"] as JsonObject
        else -> entry
    }
    WantedSong(
        title = song.text("trackName", "track", "title", "name") ?: return@mapNotNull null,
        artist = song.text("artistName", "artist") ?: return@mapNotNull null,
        album = song.text("albumName", "album"),
        durationMs = song.text("durationMs", "duration_ms")?.toLongOrNull(),
    )
}

private val SONG_LISTS = listOf("items", "tracks", "songs")

private fun JsonElement?.objects(): List<JsonObject> = (this as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

private fun JsonObject.text(vararg keys: String): String? =
    keys.firstNotNullOfOrNull { key -> (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } }
