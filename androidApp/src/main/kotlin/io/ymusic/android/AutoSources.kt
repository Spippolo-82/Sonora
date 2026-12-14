package io.ymusic.android

import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.PodcastFeature
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.playlists.PlaylistsFeature
import io.ymusic.ui.AppGraph
import io.ymusic.ui.auto.AutoTab
import io.ymusic.ui.auto.VoiceSource

/**
 * Which of Android Auto's tabs and search sources have something behind them right now: the sources the shell
 * registered in the [io.sonora.core.spi.SourceRegistry], the active music server and the installed features.
 */
internal class AutoSources(private val graph: AppGraph) {
    private val queries get() = graph.core.queries

    private val local: Boolean get() = queries.isRegistered(LocalSource.SOURCE_TYPE, LocalSource.INSTANCE_ID)

    private val youtube: Boolean get() = queries.isRegistered(YouTubeSource.SOURCE_TYPE, YouTubeSource.INSTANCE_ID)

    private val server: Boolean get() = graph.servers.account() != null

    private val podcasts: Boolean get() = graph.core.features.get<PodcastFeature>() != null

    private val playlists: Boolean get() = graph.core.features.get<PlaylistsFeature>() != null || server

    fun offers(tab: AutoTab): Boolean = when (tab) {
        AutoTab.Home -> true
        AutoTab.Server -> server
        AutoTab.Podcasts -> podcasts
        AutoTab.YtMusic, AutoTab.YouTube -> youtube
        AutoTab.Device -> local
        AutoTab.Smart -> playlists
    }

    fun offers(source: VoiceSource): Boolean = when (source) {
        VoiceSource.Server -> server
        VoiceSource.Device -> local
        VoiceSource.Podcasts -> podcasts
        VoiceSource.YtMusic -> youtube
    }
}
