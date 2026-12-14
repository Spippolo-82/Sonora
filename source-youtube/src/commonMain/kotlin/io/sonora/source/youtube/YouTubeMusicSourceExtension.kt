package io.sonora.source.youtube

import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.SourceCapability
import io.sonora.core.spi.YouTubeSource
import io.ymusic.dynamicengine.DynamicEngineManager
import kmpcommon.log.Logger

/**
 * YouTube and YouTube Music as a source, over the engine the shell runs. While the user has the source
 * switched off ([browsable] false) it stays registered with no capability, so its tracks still resolve
 * to it by address.
 */
class YouTubeMusicSourceExtension internal constructor(
    catalog: YouTubeCatalog,
    playlists: YouTubePlaylists,
    browsable: Boolean,
) : MusicSourceExtension {
    override val id: String = YouTubeSource.INSTANCE_ID
    override val sourceType: String = YouTubeSource.SOURCE_TYPE

    /** YouTube has no name of its own beside the app's label for it. */
    override val displayName: String = ""

    override val capabilities: Set<SourceCapability> = if (browsable) setOf(catalog, playlists, YouTubeShareLinks) else setOf(YouTubeShareLinks)
}

/** One engine's catalog and playlists, shared by every registration of the source. */
internal class YouTubeParts(engines: DynamicEngineManager, logger: Logger?) {
    private val links = YouTubeLinks(engines)
    private val library = YouTubeAccountLibrary(engines, links, logger)
    private val catalog = YouTubeCatalog(engines, links, library, logger)
    private val playlists = YouTubePlaylists(engines, links, library, logger)

    fun extension(browsable: Boolean) = YouTubeMusicSourceExtension(catalog, playlists, browsable)
}
