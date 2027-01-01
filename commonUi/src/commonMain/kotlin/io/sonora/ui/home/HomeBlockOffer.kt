package io.sonora.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import io.sonora.core.spi.ScrobbleService
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.sources.ActiveSources
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.DiscoverTab
import io.ymusic.ui.HomeBlock
import io.ymusic.ui.HomeBlockSource
import io.ymusic.ui.MergedHomeSource
import io.ymusic.ui.rememberScrobbleAccounts
import io.ymusic.ui.serverSourceKey

/** What the merged Home can show with the sources switched on: [available] names each block source, [offers] says which blocks. */
internal class HomeBlockOffer(
    private val sources: List<MergedHomeSource>,
    private val active: ActiveSources,
    private val server: MusicServer?,
    private val youtubeTabs: List<DiscoverTab>,
    private val local: Boolean,
    private val podcasts: Boolean,
    val listenBrainz: Boolean,
) {
    private val showServer = server != null && active.isOn(server.account)

    val available: Map<HomeBlockSource, String?> = HomeBlockSource.entries.filter(::shows).associateWith { sourceOf(it)?.title }

    private fun shows(kind: HomeBlockSource): Boolean = when (kind) {
        HomeBlockSource.Mixed -> true
        HomeBlockSource.Server -> showServer
        HomeBlockSource.Local -> active.local && local
        HomeBlockSource.Podcasts -> active.podcasts && podcasts
        HomeBlockSource.YouTube -> active.youtube
        HomeBlockSource.YouTubeMusic -> active.youtubeMusic
    }

    fun sourceOf(kind: HomeBlockSource): MergedHomeSource? {
        val key = when (kind) {
            HomeBlockSource.Mixed -> null
            HomeBlockSource.Server -> server?.let { serverSourceKey(it.account) }
            HomeBlockSource.Local -> AppSource.Local.key
            HomeBlockSource.Podcasts -> AppSource.Podcasts.key
            HomeBlockSource.YouTube -> AppSource.YouTube.key
            HomeBlockSource.YouTubeMusic -> AppSource.YouTubeMusic.key
        }
        return key?.let { wanted -> sources.firstOrNull { it.key == wanted } }
    }

    fun offers(block: HomeBlock): Boolean = when (block) {
        HomeBlock.ListenBrainz, HomeBlock.ListenBrainzArtists -> listenBrainz
        HomeBlock.ServerRecent -> server != null && AlbumSort.Recent in server.albumSorts
        HomeBlock.ServerMostPlayed -> server != null && AlbumSort.MostPlayed in server.albumSorts
        HomeBlock.Favorites, HomeBlock.FavoriteArtists -> active.without(AppSource.Podcasts.key).on.isNotEmpty()
        // The Favorites shelf shows the same albums.
        HomeBlock.ServerStarred -> false
        HomeBlock.ServerRandom -> server != null && AlbumSort.Random in server.albumSorts
        HomeBlock.ServerRecentlyPlayed -> server != null && SongSort.RecentlyPlayed in server.songSorts
        else -> block.youtubeTab?.let { it in youtubeTabs } ?: true
    }
}

@Composable
internal fun homeBlockOffer(
    graph: AppGraph,
    sources: List<MergedHomeSource>,
    active: ActiveSources,
    server: MusicServer?,
    youtubeTabs: List<DiscoverTab>,
    podcasts: Boolean,
): HomeBlockOffer {
    val scrobbleAccounts by rememberScrobbleAccounts(graph)
    return HomeBlockOffer(sources, active, server, youtubeTabs, graph.mediaStore != null, podcasts, ScrobbleService.ListenBrainz in scrobbleAccounts)
}
