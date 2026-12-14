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
 * One added server as a source. Its client and lyrics stay offered while the user has the source switched
 * off ([browsable] false), since the play queue, downloads and Now Playing still reach its songs; only its
 * browsing, search, streaming, Home shelves and playlists go.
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
        if (browsable) {
            val map = ServerMappers(server)
            add(ServerCatalog(server, map))
            add(ServerPlaylistCapabilities(server, map))
        }
    }

    override suspend fun lyrics(track: CanonicalTrack): Lyrics? =
        server.lyrics(track.uri.entityId)?.let { Lyrics(it, server.account.kind.label) }
}
