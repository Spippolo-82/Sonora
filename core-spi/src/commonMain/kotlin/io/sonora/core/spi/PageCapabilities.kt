package io.sonora.core.spi

import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import kotlinx.serialization.json.JsonObject

/** What the pages of a source's albums and artists read; a source may offer it without listing its library. */
interface EntityPagesCapability : SourceCapability {
    suspend fun albumTracks(album: MediaUri): List<CanonicalTrack>

    suspend fun artistAlbums(artist: MediaUri): List<CanonicalAlbum>

    /** [artist] by name and picture, null when the source has none by that address. */
    suspend fun artist(artist: MediaUri): CanonicalArtist? {
        val albums = artistAlbums(artist)
        val name = albums.firstNotNullOfOrNull { album -> album.artists.firstOrNull { it.uri == artist }?.name } ?: return null
        return CanonicalArtist(artist, name, artworkUrl = albums.firstNotNullOfOrNull { it.artworkUrl })
    }
}

/** What a source tells of an artist beside its albums; [similar] are artists it has too. */
class ArtistDetails(val biography: String?, val imageUrl: String?, val similar: List<CanonicalArtist>)

/** A source that tells of its artists itself, asked before Wikipedia and the similar artists found by name. */
interface ArtistDetailsCapability : SourceCapability {
    suspend fun artistDetails(artist: MediaUri): ArtistDetails
}

/** What the page of a source's playlist reads. */
interface PlaylistPagesCapability : SourceCapability {
    suspend fun playlistTracks(playlist: MediaUri): List<CanonicalTrack>
}

/** Each call is allowed only where the playlist's [io.sonora.core.model.PlaylistCapabilities] say so. */
interface PlaylistEditCapability : SourceCapability {
    suspend fun renamePlaylist(playlist: MediaUri, name: String)

    suspend fun deletePlaylist(playlist: MediaUri)
}

/** A source whose playlists lose single songs, where [io.sonora.core.model.PlaylistCapabilities.canAddTracks] is set. */
interface PlaylistTrackRemovalCapability : SourceCapability {
    /** Takes out the song at [position] of [PlaylistPagesCapability.playlistTracks]' list. */
    suspend fun removeTrack(playlist: MediaUri, position: Int)

    /** Puts [track] at [position], as undoing [removeTrack] does. */
    suspend fun insertTrack(playlist: MediaUri, position: Int, track: MediaUri)
}

/** A source that fills its smart playlists from rules the user edits, in Navidrome's smart playlist form. */
interface PlaylistRulesCapability : SourceCapability {
    /** Whether the source takes rules now; one may learn it only once signed in. */
    val editsRules: Boolean get() = true

    /** The rules of [playlist], null when it has none. */
    suspend fun playlistRules(playlist: MediaUri): JsonObject?

    suspend fun savePlaylistRules(playlist: MediaUri, name: String, rules: JsonObject): CanonicalPlaylist

    /** The values the source holds for the text field [key], to suggest in a rule. */
    suspend fun ruleValues(key: String): List<String> = emptyList()
}
