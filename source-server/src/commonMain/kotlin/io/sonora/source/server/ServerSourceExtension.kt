package io.sonora.source.server

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.Lyrics
import io.sonora.core.spi.LyricsProviderCapability
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.SourceCapability
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServerCapability
import io.sonora.core.spi.server.ServerSource

/**
 * One added server as a source. Its client, lyrics, pages and everything about a song at hand stay offered while the
 * user has the source switched off ([browsable] false), since the play queue, downloads, smart playlists and Now
 * Playing still reach them; only its browsing, search, Home shelves and list of playlists go.
 */
class ServerSourceExtension(override val server: MusicServer, browsable: Boolean = true) :
    MusicSourceExtension,
    MusicServerCapability,
    LyricsProviderCapability {
    override val id: String = ServerSource.instanceId(server.account)
    override val sourceType: String = ServerSource.SOURCE_TYPE
    override val displayName: String = server.account.name.ifEmpty { server.account.baseUrl }

    override val capabilities: Set<SourceCapability> = buildSet {
        add(this@ServerSourceExtension)
        add(ServerShareCapability(server))
        val map = ServerMappers(server)
        add(ServerTracks(server, map))
        add(ServerCollection(server, map))
        add(ServerFavorites(server, map))
        if (server.ratesItems) add(ServerRatings(server, map))
        if (server.editsTags) add(ServerTags(server, map))
        val pages = ServerPages(server, map)
        val playlistPages = ServerPlaylistPages(server, map)
        add(pages)
        add(playlistPages)
        if (browsable) {
            add(ServerCatalog(server, map, pages))
            add(ServerPlaylistCapabilities(server, map, playlistPages))
        }
    }

    override suspend fun lyrics(track: CanonicalTrack): Lyrics? =
        server.lyrics(track.uri.entityId)?.let { Lyrics(it, server.account.kind.label) }
}
