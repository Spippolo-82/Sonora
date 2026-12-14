package io.sonora.core.spi.playlists

import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.AppFeatureComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

/** A playlist whose songs may come from any source: YouTube, a music server, this device, podcasts. */
data class MixedPlaylist(val id: Long, val name: String, val size: Int, val thumbnailUrl: String?)

/**
 * A mixed playlist's songs in their stored form: one object per song, as the app's queue codec writes it,
 * with `server` set to the `<server id>/<song id>` a server song was saved with.
 */
class MixedPlaylistEntries(val name: String, val entries: List<JsonObject>)

/** Named playlists of songs from any source, kept in the app's play-history database. */
interface MixedPlaylists {
    val changes: Flow<Unit>

    suspend fun create(name: String, entries: List<JsonObject>): Long

    /** Most recently changed first. */
    suspend fun playlists(): List<MixedPlaylist>

    suspend fun load(id: Long): MixedPlaylistEntries?

    suspend fun rename(id: Long, name: String)

    suspend fun setEntries(id: Long, entries: List<JsonObject>)

    /** Adds [entries] at the end; nothing when the playlist is gone. */
    suspend fun append(id: Long, entries: List<JsonObject>)

    suspend fun delete(id: Long)
}

/** The smart playlists, kept in the settings, and the rules that pick their songs. */
interface SmartPlaylists {
    val playlists: Flow<List<SmartPlaylist>>

    fun all(): List<SmartPlaylist>

    /** Adds [playlist], or replaces the one with its id. */
    suspend fun save(playlist: SmartPlaylist)

    suspend fun delete(id: Long)

    /** The [candidates] matching [playlist]'s rules, in its sort order and cut to its limit. CPU-bound. */
    fun <T : SmartSong> pick(playlist: SmartPlaylist, candidates: List<T>, stats: SmartSongStats, now: Long): List<T>
}

/** The registered sources' own playlists; [error] is the first source that could not list its own. */
class SourcePlaylistList(val playlists: List<CanonicalPlaylist>, val error: Exception?)

/**
 * The playlists the registered sources keep themselves, over their playlist capabilities. A change is allowed
 * only where the playlist's [io.sonora.core.model.PlaylistCapabilities] say so.
 */
interface SourcePlaylists {
    suspend fun playlists(): SourcePlaylistList

    suspend fun tracks(playlist: MediaUri): List<CanonicalTrack>

    /** A new playlist of the source instance [sourceType]/[instanceId]. */
    suspend fun create(sourceType: String, instanceId: String, name: String, tracks: List<MediaUri>): CanonicalPlaylist

    suspend fun addTracks(playlist: CanonicalPlaylist, tracks: List<MediaUri>)

    suspend fun rename(playlist: CanonicalPlaylist, name: String)

    suspend fun delete(playlist: CanonicalPlaylist)
}

/** Mixed and smart playlists, and the sources' own, installed by the platform shells before the app starts. */
interface PlaylistsFeature : AppFeatureComponent {
    /** Null where the app keeps no play-history database. */
    val mixed: MixedPlaylists?

    val smart: SmartPlaylists

    val sources: SourcePlaylists

    /** Opens the picker that adds the songs [load] gives, in stored form, to a mixed playlist or a new one. */
    fun addToMixed(load: suspend () -> List<JsonObject>)
}
