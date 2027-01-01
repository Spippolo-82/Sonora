package io.ymusic.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.ymusic.settings.AppSettings
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.auto_favorite_albums
import io.ymusic.ui.resources.discover_for_you
import io.ymusic.ui.resources.home_block_showcase
import io.ymusic.ui.resources.home_block_yt_shortcuts
import io.ymusic.ui.resources.home_favorite_artists
import io.ymusic.ui.resources.home_playlists
import io.ymusic.ui.resources.lb_artists
import io.ymusic.ui.resources.lb_playlists
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.local_home_most_played
import io.ymusic.ui.resources.local_home_recent
import io.ymusic.ui.resources.podcast_latest
import io.ymusic.ui.resources.quick_mixes
import io.ymusic.ui.resources.server_home_most_played
import io.ymusic.ui.resources.server_home_random
import io.ymusic.ui.resources.server_home_recent
import io.ymusic.ui.resources.tab_music
import io.ymusic.ui.resources.ytmusic_tab_charts
import io.ymusic.ui.resources.ytmusic_tab_explore
import io.ymusic.ui.resources.ytmusic_tab_new_releases
import org.jetbrains.compose.resources.StringResource

/** Where a [HomeBlock]'s content comes from; [Mixed] draws from every source. */
internal enum class HomeBlockSource { Mixed, Server, Local, Podcasts, YouTube, YouTubeMusic }

/** One shelf of the merged Home; [id] is its stable name in [AppSettings.homeLayout]. */
internal enum class HomeBlock(
    val id: String,
    val source: HomeBlockSource,
    val title: StringResource,
    val shownByDefault: Boolean,
    val youtubeTab: DiscoverTab? = null,
    /** Whether the block is a shelf of cards, whose count and rows the user sets. */
    val shelf: Boolean = true,
) {
    Showcase("showcase", HomeBlockSource.Mixed, Res.string.home_block_showcase, true, shelf = false),
    QuickMixes("quick_mixes", HomeBlockSource.Mixed, Res.string.quick_mixes, true, shelf = false),
    Playlists("playlists", HomeBlockSource.Mixed, Res.string.home_playlists, true),
    Favorites("favorites", HomeBlockSource.Mixed, Res.string.auto_favorite_albums, true),
    FavoriteArtists("favorites.artists", HomeBlockSource.Mixed, Res.string.home_favorite_artists, true),
    ListenBrainzArtists("listenbrainz.artists", HomeBlockSource.Mixed, Res.string.lb_artists, true),
    ListenBrainz("listenbrainz.playlists", HomeBlockSource.Mixed, Res.string.lb_playlists, true),
    ServerRecent("server.recent", HomeBlockSource.Server, Res.string.server_home_recent, true),
    ServerMostPlayed("server.most_played", HomeBlockSource.Server, Res.string.server_home_most_played, true),
    ServerRecentlyPlayed("server.recently_played", HomeBlockSource.Server, Res.string.lib_recently_played, false),
    ServerStarred("server.starred", HomeBlockSource.Server, Res.string.auto_favorite_albums, false),
    ServerRandom("server.random", HomeBlockSource.Server, Res.string.server_home_random, false),
    LocalRecent("local.recent", HomeBlockSource.Local, Res.string.local_home_recent, true),
    LocalMostPlayed("local.most_played", HomeBlockSource.Local, Res.string.local_home_most_played, true),
    PodcastLatest("podcasts.latest", HomeBlockSource.Podcasts, Res.string.podcast_latest, true),
    YouTubeForYou("yt.home", HomeBlockSource.YouTube, Res.string.discover_for_you, true, DiscoverTab.Home),
    YouTubeMusicHome("yt.music_home", HomeBlockSource.YouTubeMusic, Res.string.discover_for_you, true, DiscoverTab.MusicHome),
    YouTubeMusic("yt.music", HomeBlockSource.YouTubeMusic, Res.string.tab_music, true, DiscoverTab.Music),
    YouTubeExplore("yt.explore", HomeBlockSource.YouTubeMusic, Res.string.ytmusic_tab_explore, false, DiscoverTab.Explore),
    YouTubeNewReleases("yt.new_releases", HomeBlockSource.YouTubeMusic, Res.string.ytmusic_tab_new_releases, false, DiscoverTab.NewReleases),
    YouTubeCharts("yt.charts", HomeBlockSource.YouTubeMusic, Res.string.ytmusic_tab_charts, false, DiscoverTab.Charts),
    YouTubeShortcuts("yt.shortcuts", HomeBlockSource.YouTubeMusic, Res.string.home_block_yt_shortcuts, true, shelf = false),
}

internal val HomeItemChoices = listOf(6, 12, 18, 24)
internal val HomeRowChoices = listOf(1, 2, 3)

internal data class HomeLayoutEntry(val block: HomeBlock, val shown: Boolean, val items: Int = 12, val rows: Int = 1)

/**
 * The stored order ("id" shown, "-id" hidden, either with an optional "/items/rows"); a block it does not name joins
 * after the one it follows by default, in its default state.
 */
internal fun parseHomeLayout(stored: String): List<HomeLayoutEntry> {
    val named = stored.split(',').mapNotNull { token ->
        val hidden = token.startsWith('-')
        val parts = token.removePrefix("-").split('/')
        val items = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, HomeItemChoices.last()) ?: 12
        val rows = parts.getOrNull(2)?.toIntOrNull()?.coerceIn(1, HomeRowChoices.last()) ?: 1
        HomeBlock.entries.firstOrNull { it.id == parts[0] }?.let { HomeLayoutEntry(it, !hidden, items, rows) }
    }.distinctBy { it.block }
    val out = named.toMutableList()
    HomeBlock.entries.forEachIndexed { index, block ->
        if (out.none { it.block == block }) {
            val after = HomeBlock.entries.take(index).lastOrNull { prior -> out.any { it.block == prior } }
            out.add(after?.let { prior -> out.indexOfFirst { it.block == prior } + 1 } ?: 0, HomeLayoutEntry(block, block.shownByDefault))
        }
    }
    return out
}

internal fun List<HomeLayoutEntry>.stored(): String = joinToString(",") { entry ->
    val id = if (entry.shown) entry.block.id else "-" + entry.block.id
    if (entry.items == 12 && entry.rows == 1) id else "$id/${entry.items}/${entry.rows}"
}
