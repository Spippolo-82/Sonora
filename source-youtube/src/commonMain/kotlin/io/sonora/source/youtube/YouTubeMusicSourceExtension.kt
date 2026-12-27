package io.sonora.source.youtube

import io.sonora.core.spi.EntityLinkCapability
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.SourceCapability
import io.sonora.core.spi.YouTubeSource
import io.ymusic.dynamicengine.DynamicEngineManager
import kmpcommon.log.Logger

/**
 * YouTube and YouTube Music as a source, over the engine the shell runs. Search, the Home feed and the library are
 * YouTube Music's; with only the videos on it links and keeps playlists. What concerns a video at hand (playing it, its
 * heart, its download, its share link) and the liked songs smart playlists read stay offered with both off, since the
 * queue and those playlists still hold its tracks.
 */
class YouTubeMusicSourceExtension internal constructor(
    catalog: YouTubeCatalog,
    playlists: YouTubePlaylists,
    tracks: YouTubeTracks,
    favorites: YouTubeFavorites,
    switches: YouTubeSwitches,
) : MusicSourceExtension {
    override val id: String = YouTubeSource.INSTANCE_ID
    override val sourceType: String = YouTubeSource.SOURCE_TYPE

    /** YouTube has no name of its own beside the app's label for it. */
    override val displayName: String = ""

    override val capabilities: Set<SourceCapability> = buildSet {
        add(tracks)
        add(favorites)
        add(YouTubeShareLinks)
        if (switches.music) add(catalog) else if (switches.videos) add(YouTubeEntityLinks(catalog))
        if (switches.music || switches.videos) add(playlists)
    }
}

private class YouTubeEntityLinks(catalog: YouTubeCatalog) : EntityLinkCapability by catalog

/** One engine's catalog and playlists, shared by every registration of the source. */
internal class YouTubeParts(engines: DynamicEngineManager, logger: Logger?) {
    private val links = YouTubeLinks(engines)
    private val library = YouTubeAccountLibrary(engines, links, logger)
    private val catalog = YouTubeCatalog(engines, links, library, logger)
    private val playlists = YouTubePlaylists(engines, links, library, logger)

    private val tracks = YouTubeTracks(library)
    private val favorites = YouTubeFavorites(engines, logger)

    fun extension(switches: YouTubeSwitches) = YouTubeMusicSourceExtension(catalog, playlists, tracks, favorites, switches)
}
