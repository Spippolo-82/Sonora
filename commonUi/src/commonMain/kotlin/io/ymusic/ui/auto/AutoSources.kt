package io.ymusic.ui.auto

import io.sonora.core.marks.activeSources
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.playlists.PlaylistsFeature
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.sources.asks
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import io.ymusic.ui.otherSources
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * What Android Auto and voice may use right now: the sources that are there and that the user left on in the menu,
 * and the features that are on.
 */
class AutoSources(private val graph: AppGraph) {
    private val queries get() = graph.core.queries

    private val active: ActiveSources get() = activeSources(graph)

    /** The active music server; null while it is off. */
    fun server(): ServerAccount? = graph.servers.account()?.takeIf { active.isOn(it) }

    fun offers(tab: AutoTab): Boolean = when (tab) {
        AutoTab.Home -> true
        AutoTab.Server -> server() != null
        AutoTab.Podcasts -> active.podcasts
        AutoTab.YtMusic -> youtube && active.youtubeMusic
        AutoTab.YouTube -> youtube && active.youtube
        AutoTab.Device -> local
        AutoTab.Smart -> graph.core.features.get<PlaylistsFeature>() != null || server() != null
    }

    fun offers(section: AutoHomeSection): Boolean = when (section) {
        AutoHomeSection.ServerRecent, AutoHomeSection.ServerMixes, AutoHomeSection.ServerMostPlayed, AutoHomeSection.ServerRandom -> server() != null
        AutoHomeSection.YtForYou -> offers(AutoTab.YouTube)
        AutoHomeSection.YtMusicHome -> offers(AutoTab.YtMusic)
        AutoHomeSection.RecentPlay -> local
        AutoHomeSection.SmartPlaylists -> true
    }

    /** YouTube Music's answers are YouTube's videos too, so either one on offers them. */
    fun offers(source: VoiceSource): Boolean = when (source) {
        VoiceSource.Server -> server() != null || otherServers().isNotEmpty()
        VoiceSource.Device -> local
        VoiceSource.Podcasts -> active.podcasts
        VoiceSource.YtMusic -> youtube && (active.youtubeMusic || active.youtube)
    }

    /** The servers that are on besides the active one. */
    fun otherServers(): List<MusicSourceExtension> {
        val accounts = graph.servers.accounts()
        val on = active
        return accounts.filter { it.id != graph.servers.account()?.id && on.isOn(it) }.mapNotNull(::extensionOf)
    }

    /** The sources that are on and are none of the app's own kinds. */
    fun others(): List<MusicSourceExtension> {
        val accounts = graph.servers.accounts()
        val on = active
        return graph.core.sources.otherSources().filter { on.asks(it, accounts) }
    }

    /** The device's library, while it is on. */
    fun device(): MusicSourceExtension? = graph.core.sources[LocalSource.SOURCE_TYPE, LocalSource.INSTANCE_ID]?.takeIf { active.local }

    /** Emits when any of the above may answer otherwise. */
    fun changes(): Flow<List<Any?>> = combine(
        graph.servers.accountFlow(),
        graph.servers.accountsFlow(),
        graph.core.sources.activeSources,
        graph.settings.flow(AppSettings.activeSources),
        graph.settings.flow(AppSettings.podcastsEnabled),
    ) { account, accounts, _, on, podcasts ->
        listOf(account?.id, accounts.map { it.id }, graph.core.sources.otherSources().map { it.id }, on, podcasts)
    }.distinctUntilChanged()

    private val local: Boolean get() = active.local

    private val youtube: Boolean get() = queries.isRegistered(YouTubeSource.SOURCE_TYPE, YouTubeSource.INSTANCE_ID)

    private fun extensionOf(account: ServerAccount): MusicSourceExtension? =
        graph.core.sources[ServerSource.SOURCE_TYPE, ServerSource.instanceId(account)]
}
