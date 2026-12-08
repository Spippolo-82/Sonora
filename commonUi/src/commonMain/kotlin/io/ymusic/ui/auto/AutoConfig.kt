package io.ymusic.ui.auto

import io.ymusic.settings.SettingsStore
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.auto_home_for_you
import io.ymusic.ui.resources.auto_home_ytm
import io.ymusic.ui.resources.auto_smart_playlists
import io.ymusic.ui.resources.auto_tab_smart
import io.ymusic.ui.resources.discover_yt_music
import io.ymusic.ui.resources.nd_sort_most_played
import io.ymusic.ui.resources.nd_sort_random
import io.ymusic.ui.resources.nd_sort_recent
import io.ymusic.ui.resources.playlist_recent_play
import io.ymusic.ui.resources.section_podcasts
import io.ymusic.ui.resources.section_server
import io.ymusic.ui.resources.section_yt_music
import io.ymusic.ui.resources.server_mixes
import io.ymusic.ui.resources.source_local
import io.ymusic.ui.resources.source_youtube
import io.ymusic.ui.resources.tab_home
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.StringResource

/** A choice the Android Auto settings list: a stable [key] for storage, its [label], and whether it starts on. */
interface AutoChoice {
    val key: String
    val label: StringResource
    val onByDefault: Boolean
}

/** What a root tab of the car's browser can hold. */
enum class AutoTab(override val key: String, override val label: StringResource, override val onByDefault: Boolean = true) : AutoChoice {
    Home("home", Res.string.tab_home),
    Server("server", Res.string.section_server),
    Podcasts("podcasts", Res.string.section_podcasts),
    YtMusic("ytmusic", Res.string.section_yt_music),
    YouTube("youtube", Res.string.source_youtube),
    Device("device", Res.string.source_local),
    Smart("smart", Res.string.auto_tab_smart),
}

/** How the car lays out a tab's pages: [Automatic] keeps each page's own choice. */
enum class AutoView(val key: String) { Automatic("auto"), Grid("grid"), List("list") }

/** The shelves of the car's Home tab, in the order they show. */
enum class AutoHomeSection(override val key: String, override val label: StringResource, override val onByDefault: Boolean = true) : AutoChoice {
    ServerRecent("server_recent", Res.string.nd_sort_recent),
    ServerMixes("server_mixes", Res.string.server_mixes),
    YtForYou("yt_for_you", Res.string.auto_home_for_you),
    ServerMostPlayed("server_most_played", Res.string.nd_sort_most_played),
    SmartPlaylists("smart_playlists", Res.string.auto_smart_playlists),
    RecentPlay("recent_play", Res.string.playlist_recent_play),
    ServerRandom("server_random", Res.string.nd_sort_random, onByDefault = false),
    YtMusicHome("ytm_home", Res.string.auto_home_ytm, onByDefault = false),
}

/** A source "play X" by voice and the car's search look in, each list in the order the user set. */
enum class VoiceSource(override val key: String, override val label: StringResource, override val onByDefault: Boolean = true) : AutoChoice {
    Server("server", Res.string.section_server),
    Device("device", Res.string.source_local),
    Podcasts("podcasts", Res.string.section_podcasts),
    YtMusic("ytmusic", Res.string.discover_yt_music),
}

/** One entry of an ordered, switchable list. */
data class Toggled<T>(val item: T, val on: Boolean)

/**
 * Android Auto's layout as the user set it in the settings: each list is stored as its keys in order, an off one
 * prefixed with `-`. A choice missing from what is stored (one added since) joins at the end, as its default says.
 */
object AutoConfig {
    private const val TABS = "auto.tabs"
    private const val HOME = "auto.home"
    private const val VOICE = "auto.voice"
    private const val SEARCH = "auto.search"
    private const val VIEWS = "auto.views"

    fun tabs(settings: SettingsStore): List<Toggled<AutoTab>> = read(settings, TABS, AutoTab.entries)

    fun homeSections(settings: SettingsStore): List<Toggled<AutoHomeSection>> = read(settings, HOME, AutoHomeSection.entries)

    fun voiceSources(settings: SettingsStore): List<Toggled<VoiceSource>> = read(settings, VOICE, VoiceSource.entries)

    fun searchSources(settings: SettingsStore): List<Toggled<VoiceSource>> = read(settings, SEARCH, VoiceSource.entries)

    /** Each tab's [AutoView], stored as `tab:view` pairs; a tab not named is [AutoView.Automatic]. */
    fun views(settings: SettingsStore): Map<AutoTab, AutoView> =
        settings.string(VIEWS, "").value.split(',').mapNotNull { pair ->
            val tab = AutoTab.entries.firstOrNull { it.key == pair.substringBefore(':') }
            val view = AutoView.entries.firstOrNull { it.key == pair.substringAfter(':') }
            if (tab == null || view == null) null else tab to view
        }.toMap()

    suspend fun putView(settings: SettingsStore, tab: AutoTab, view: AutoView) {
        val next = views(settings) + (tab to view)
        settings.putString(VIEWS, next.filterValues { it != AutoView.Automatic }.entries.joinToString(",") { "${it.key.key}:${it.value.key}" })
    }

    suspend fun putTabs(settings: SettingsStore, list: List<Toggled<AutoTab>>) = write(settings, TABS, list)

    suspend fun putHomeSections(settings: SettingsStore, list: List<Toggled<AutoHomeSection>>) = write(settings, HOME, list)

    suspend fun putVoiceSources(settings: SettingsStore, list: List<Toggled<VoiceSource>>) = write(settings, VOICE, list)

    suspend fun putSearchSources(settings: SettingsStore, list: List<Toggled<VoiceSource>>) = write(settings, SEARCH, list)

    /** Emits whenever any list or a tab's view changes. */
    fun changes(settings: SettingsStore): Flow<List<String>> =
        combine(
            settings.string(TABS, ""),
            settings.string(HOME, ""),
            settings.string(VOICE, ""),
            settings.string(SEARCH, ""),
            settings.string(VIEWS, ""),
        ) { a, b, c, d, e -> listOf(a, b, c, d, e) }.distinctUntilChanged()

    private fun <T : AutoChoice> read(settings: SettingsStore, key: String, all: List<T>): List<Toggled<T>> {
        val stored = settings.string(key, "").value.split(',').filter { it.isNotBlank() }.mapNotNull { token ->
            val off = token.startsWith('-')
            all.firstOrNull { it.key == token.removePrefix("-") }?.let { Toggled(it, !off) }
        }.distinctBy { it.item }
        return stored + all.filter { choice -> stored.none { it.item == choice } }.map { Toggled(it, it.onByDefault) }
    }

    private suspend fun <T : AutoChoice> write(settings: SettingsStore, key: String, list: List<Toggled<T>>) {
        settings.putString(key, list.joinToString(",") { (if (it.on) "" else "-") + it.item.key })
    }
}
