package io.sonora.ui.settings.search

import io.sonora.core.spi.WaveformFeature
import io.ymusic.settings.AppSettings
import io.ymusic.settings.BoolSetting
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import io.ymusic.ui.SeekStyle
import io.ymusic.ui.SettingsPage
import io.ymusic.ui.platformUsesTouch
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.app_log_title
import io.ymusic.ui.resources.downloads_wifi_only
import io.ymusic.ui.resources.downloads_wifi_only_hint
import io.ymusic.ui.resources.home_size
import io.ymusic.ui.resources.home_spacing
import io.ymusic.ui.resources.intro_settings_hint
import io.ymusic.ui.resources.intro_settings_title
import io.ymusic.ui.resources.menu_download_location
import io.ymusic.ui.resources.personalization_covers
import io.ymusic.ui.resources.personalization_home
import io.ymusic.ui.resources.personalization_home_blocks
import io.ymusic.ui.resources.personalization_home_blocks_hint
import io.ymusic.ui.resources.settings_accent_color
import io.ymusic.ui.resources.settings_audio_focus
import io.ymusic.ui.resources.settings_auto_home
import io.ymusic.ui.resources.settings_auto_search
import io.ymusic.ui.resources.settings_auto_search_hint
import io.ymusic.ui.resources.settings_auto_tabs
import io.ymusic.ui.resources.settings_auto_tabs_hint
import io.ymusic.ui.resources.settings_auto_update
import io.ymusic.ui.resources.settings_auto_update_hint
import io.ymusic.ui.resources.settings_auto_voice
import io.ymusic.ui.resources.settings_auto_voice_hint
import io.ymusic.ui.resources.settings_autodj
import io.ymusic.ui.resources.settings_autodj_all_sources
import io.ymusic.ui.resources.settings_autodj_all_sources_hint
import io.ymusic.ui.resources.settings_autodj_count
import io.ymusic.ui.resources.settings_autodj_hint
import io.ymusic.ui.resources.settings_autodj_threshold
import io.ymusic.ui.resources.settings_bottom_bar_page
import io.ymusic.ui.resources.settings_caption_style
import io.ymusic.ui.resources.settings_caption_style_hint
import io.ymusic.ui.resources.settings_cast_yields
import io.ymusic.ui.resources.settings_cast_yields_hint
import io.ymusic.ui.resources.settings_content_locale_hint
import io.ymusic.ui.resources.settings_content_region
import io.ymusic.ui.resources.settings_cover_favorite
import io.ymusic.ui.resources.settings_cover_favorite_hint
import io.ymusic.ui.resources.settings_cover_rating
import io.ymusic.ui.resources.settings_cover_rating_hint
import io.ymusic.ui.resources.settings_crossfade
import io.ymusic.ui.resources.settings_crossfade_same_album
import io.ymusic.ui.resources.settings_crossfade_same_album_hint
import io.ymusic.ui.resources.settings_enable_pip
import io.ymusic.ui.resources.settings_enable_pip_hint
import io.ymusic.ui.resources.settings_energy_saver
import io.ymusic.ui.resources.settings_energy_saver_hint
import io.ymusic.ui.resources.settings_engine
import io.ymusic.ui.resources.settings_engine_hint
import io.ymusic.ui.resources.settings_eq_hint
import io.ymusic.ui.resources.settings_fade_on_pause
import io.ymusic.ui.resources.settings_fade_on_pause_hint
import io.ymusic.ui.resources.settings_language
import io.ymusic.ui.resources.settings_layout
import io.ymusic.ui.resources.settings_layout_hint
import io.ymusic.ui.resources.settings_licenses
import io.ymusic.ui.resources.settings_menu_drawer
import io.ymusic.ui.resources.settings_menu_drawer_hint
import io.ymusic.ui.resources.settings_menu_song
import io.ymusic.ui.resources.settings_menu_song_hint
import io.ymusic.ui.resources.settings_normalization
import io.ymusic.ui.resources.settings_normalization_preamp
import io.ymusic.ui.resources.settings_player_actions
import io.ymusic.ui.resources.settings_player_actions_hint
import io.ymusic.ui.resources.settings_player_background
import io.ymusic.ui.resources.settings_player_bars
import io.ymusic.ui.resources.settings_player_bars_hint
import io.ymusic.ui.resources.settings_player_blur
import io.ymusic.ui.resources.settings_player_lyric_line
import io.ymusic.ui.resources.settings_player_lyric_line_hint
import io.ymusic.ui.resources.settings_player_seek
import io.ymusic.ui.resources.settings_prevent_clipping
import io.ymusic.ui.resources.settings_prevent_clipping_hint
import io.ymusic.ui.resources.settings_quick_download
import io.ymusic.ui.resources.settings_section_about
import io.ymusic.ui.resources.settings_section_appearance
import io.ymusic.ui.resources.settings_section_audio_video
import io.ymusic.ui.resources.settings_section_auto
import io.ymusic.ui.resources.settings_section_autodj
import io.ymusic.ui.resources.settings_section_content
import io.ymusic.ui.resources.settings_section_downloads
import io.ymusic.ui.resources.settings_section_engine
import io.ymusic.ui.resources.settings_section_menus
import io.ymusic.ui.resources.settings_section_normalization
import io.ymusic.ui.resources.settings_section_player_look
import io.ymusic.ui.resources.settings_section_queue
import io.ymusic.ui.resources.settings_section_queue_swipe
import io.ymusic.ui.resources.settings_section_streaming
import io.ymusic.ui.resources.settings_section_swipe
import io.ymusic.ui.resources.settings_section_transitions
import io.ymusic.ui.resources.settings_server_scrobble
import io.ymusic.ui.resources.settings_server_scrobble_hint
import io.ymusic.ui.resources.settings_skip_silence
import io.ymusic.ui.resources.settings_skip_silence_hint
import io.ymusic.ui.resources.settings_skip_unplayable
import io.ymusic.ui.resources.settings_skip_unplayable_hint
import io.ymusic.ui.resources.settings_smart_fades
import io.ymusic.ui.resources.settings_smart_fades_hint
import io.ymusic.ui.resources.settings_sonos_match_volume
import io.ymusic.ui.resources.settings_sonos_match_volume_hint
import io.ymusic.ui.resources.settings_source_code
import io.ymusic.ui.resources.settings_speed_hint
import io.ymusic.ui.resources.settings_stream_mobile
import io.ymusic.ui.resources.settings_stream_wifi
import io.ymusic.ui.resources.settings_swipe_left
import io.ymusic.ui.resources.settings_swipe_right
import io.ymusic.ui.resources.settings_terms
import io.ymusic.ui.resources.settings_theme
import io.ymusic.ui.resources.settings_theme_artwork
import io.ymusic.ui.resources.settings_theme_artwork_hint
import io.ymusic.ui.resources.settings_theme_wallpaper
import io.ymusic.ui.resources.settings_theme_wallpaper_hint
import io.ymusic.ui.resources.settings_waveform_streamed
import io.ymusic.ui.resources.settings_waveform_streamed_hint
import io.ymusic.ui.resources.settings_waveform_wifi_only
import io.ymusic.ui.resources.settings_waveform_wifi_only_hint
import io.ymusic.ui.resources.settings_window_buttons
import io.ymusic.ui.resources.settings_window_rounded
import io.ymusic.ui.resources.settings_window_rounded_hint
import io.ymusic.ui.resources.settings_yt_stable_volume
import io.ymusic.ui.resources.settings_yt_stable_volume_hint
import io.ymusic.ui.resources.smart_downloads
import io.ymusic.ui.resources.smart_downloads_favorites
import io.ymusic.ui.resources.smart_downloads_favorites_hint
import io.ymusic.ui.resources.smart_downloads_hint
import io.ymusic.ui.resources.smart_downloads_limit
import io.ymusic.ui.resources.smart_downloads_playlists
import io.ymusic.ui.resources.smart_downloads_wifi
import io.ymusic.ui.resources.smart_downloads_wifi_hint
import io.ymusic.ui.resources.song_cache_hint
import io.ymusic.ui.resources.song_cache_section
import io.ymusic.ui.resources.song_cache_server
import io.ymusic.ui.resources.song_cache_youtube
import io.ymusic.ui.resources.sound_eq
import io.ymusic.ui.resources.sound_speed
import io.ymusic.ui.resources.storage_title
import org.jetbrains.compose.resources.StringResource

/**
 * A row of a Settings page as a search finds it: its [title] and [hint] as the row shows them, the [section] it
 * sits in, and its [toggle] when the row is a switch the results can flip. [shown] mirrors when the page shows it.
 */
internal class CatalogRow(
    val page: SettingsPage,
    val title: StringResource,
    val hint: StringResource? = null,
    val section: StringResource? = null,
    val toggle: BoolSetting? = null,
    val shown: (AppGraph) -> Boolean = { true },
)

private fun hasServer(graph: AppGraph) = graph.servers.accounts().isNotEmpty()

/** Every row of the Settings pages; a row added to a page is added here too, or a search cannot find it. */
internal val SettingsCatalog: List<CatalogRow> = buildList {
    fun section(page: SettingsPage, section: StringResource, shown: (AppGraph) -> Boolean = { true }, rows: SectionScope.() -> Unit) {
        add(CatalogRow(page, section, shown = shown))
        SectionScope(page, section, shown, this).rows()
    }
    val appearance = SettingsPage.Appearance
    section(appearance, Res.string.settings_section_appearance) {
        row(Res.string.settings_theme)
        row(Res.string.settings_accent_color)
        row(Res.string.settings_layout, Res.string.settings_layout_hint)
        row(Res.string.settings_theme_wallpaper, Res.string.settings_theme_wallpaper_hint, AppSettings.themeFromWallpaper) { it.systemAccent != null }
        row(Res.string.settings_theme_artwork, Res.string.settings_theme_artwork_hint, AppSettings.themeFromArtwork)
        row(Res.string.settings_window_buttons) { it.windowStyleSettings }
        row(Res.string.settings_window_rounded, Res.string.settings_window_rounded_hint, AppSettings.windowRoundedCorners) { it.windowStyleSettings }
        row(Res.string.settings_language)
    }

    val look = SettingsPage.Personalization
    section(look, Res.string.personalization_home) {
        row(Res.string.home_size)
        row(Res.string.home_spacing)
        row(Res.string.personalization_home_blocks, Res.string.personalization_home_blocks_hint)
    }
    section(look, Res.string.personalization_covers) {
        row(Res.string.settings_cover_favorite, Res.string.settings_cover_favorite_hint, AppSettings.coverFavoriteBadge)
        row(Res.string.settings_cover_rating, Res.string.settings_cover_rating_hint, AppSettings.coverRatingStars)
    }
    section(look, Res.string.settings_section_player_look) {
        row(Res.string.settings_player_background)
        row(Res.string.settings_player_blur)
        row(Res.string.settings_player_seek)
        row(Res.string.settings_waveform_streamed, Res.string.settings_waveform_streamed_hint, AppSettings.waveformStreamed, ::drawsWaveforms)
        row(Res.string.settings_waveform_wifi_only, Res.string.settings_waveform_wifi_only_hint, AppSettings.waveformWifiOnly) { drawsWaveforms(it) && it.settings.flow(AppSettings.waveformStreamed).value }
        row(Res.string.settings_player_lyric_line, Res.string.settings_player_lyric_line_hint, AppSettings.playerLyricLine)
        row(Res.string.settings_player_bars, Res.string.settings_player_bars_hint, AppSettings.playerBars)
        row(Res.string.settings_player_actions, Res.string.settings_player_actions_hint)
    }
    section(look, Res.string.settings_section_menus) {
        row(Res.string.settings_bottom_bar_page) { platformUsesTouch }
        row(Res.string.settings_menu_drawer, Res.string.settings_menu_drawer_hint)
        row(Res.string.settings_menu_song, Res.string.settings_menu_song_hint)
    }
    section(look, Res.string.settings_section_swipe, { platformUsesTouch }) {
        row(Res.string.settings_swipe_right)
        row(Res.string.settings_swipe_left)
    }
    section(look, Res.string.settings_section_queue_swipe, { platformUsesTouch }) {}
    section(look, Res.string.settings_section_auto, { it.carBrowser }) {
        row(Res.string.settings_auto_tabs, Res.string.settings_auto_tabs_hint)
        row(Res.string.settings_auto_home)
        row(Res.string.settings_auto_voice, Res.string.settings_auto_voice_hint)
        row(Res.string.settings_auto_search, Res.string.settings_auto_search_hint)
    }

    val playback = SettingsPage.Playback
    section(playback, Res.string.settings_section_engine, ::hasSonoraEngine) {
        row(Res.string.settings_engine, Res.string.settings_engine_hint)
        row(Res.string.settings_energy_saver, Res.string.settings_energy_saver_hint, AppSettings.energySaver) { graph ->
            graph.core.features.get<io.sonora.core.spi.SonoraEngineFeature>()?.let { it.active && it.energySaverAvailable.value } == true
        }
    }
    section(playback, Res.string.settings_section_audio_video) {
        row(Res.string.sound_speed, Res.string.settings_speed_hint)
        row(Res.string.sound_eq, Res.string.settings_eq_hint)
        row(Res.string.settings_caption_style, Res.string.settings_caption_style_hint)
        row(Res.string.settings_enable_pip, Res.string.settings_enable_pip_hint, AppSettings.enablePip)
        row(Res.string.settings_audio_focus) { it.audioFocusSetting }
        row(Res.string.settings_server_scrobble, Res.string.settings_server_scrobble_hint, AppSettings.serverScrobble, ::hasServer)
    }
    section(playback, Res.string.settings_section_normalization) {
        row(Res.string.settings_normalization)
        row(Res.string.settings_normalization_preamp)
        row(Res.string.settings_prevent_clipping, Res.string.settings_prevent_clipping_hint, AppSettings.preventClipping)
        row(Res.string.settings_yt_stable_volume, Res.string.settings_yt_stable_volume_hint, AppSettings.stableVolume)
    }
    section(playback, Res.string.settings_section_transitions) {
        row(Res.string.settings_crossfade)
        row(Res.string.settings_crossfade_same_album, Res.string.settings_crossfade_same_album_hint, AppSettings.crossfadeSameAlbum)
        row(Res.string.settings_smart_fades, Res.string.settings_smart_fades_hint, AppSettings.smartFades) { it.core.features.get<io.sonora.core.spi.SonoraEngineFeature>()?.active == true }
        row(Res.string.settings_skip_silence, Res.string.settings_skip_silence_hint, AppSettings.skipSilence) { it.core.features.get<io.sonora.core.spi.SonoraEngineFeature>()?.active == true }
        row(Res.string.settings_fade_on_pause, Res.string.settings_fade_on_pause_hint, AppSettings.fadeOnPause)
    }
    section(playback, Res.string.settings_section_queue) {
        row(Res.string.settings_skip_unplayable, Res.string.settings_skip_unplayable_hint, AppSettings.skipUnplayable)
        row(Res.string.settings_cast_yields, Res.string.settings_cast_yields_hint, AppSettings.castYields) { it.castPlatform != null }
        row(Res.string.settings_sonos_match_volume, Res.string.settings_sonos_match_volume_hint, AppSettings.sonosMatchVolume) { it.castPlatform != null }
    }

    val autoDj = SettingsPage.AutoDj
    section(autoDj, Res.string.settings_section_autodj) {
        row(Res.string.settings_autodj, Res.string.settings_autodj_hint, AppSettings.autoDj)
        row(Res.string.settings_autodj_threshold)
        row(Res.string.settings_autodj_count)
        row(Res.string.settings_autodj_all_sources, Res.string.settings_autodj_all_sources_hint, AppSettings.autoDjAllSources) {
            hasServer(it) && it.mediaStore != null
        }
    }

    val streaming = SettingsPage.Streaming
    section(streaming, Res.string.settings_section_streaming, ::hasServer) {
        row(Res.string.settings_stream_wifi)
        row(Res.string.settings_stream_mobile)
    }
    section(streaming, Res.string.settings_section_downloads, { it.downloads != null }) {
        row(Res.string.menu_download_location) { it.mediaStore != null }
        row(Res.string.settings_quick_download)
        row(Res.string.downloads_wifi_only, Res.string.downloads_wifi_only_hint, AppSettings.downloadsWifiOnly)
        row(Res.string.smart_downloads, Res.string.smart_downloads_hint, AppSettings.smartDownloads, ::hasServer)
        row(Res.string.smart_downloads_favorites, Res.string.smart_downloads_favorites_hint, AppSettings.smartDownloadsFavorites, ::hasServer)
        row(Res.string.smart_downloads_playlists, shown = ::hasServer)
        row(Res.string.smart_downloads_limit, shown = ::hasServer)
        row(Res.string.smart_downloads_wifi, Res.string.smart_downloads_wifi_hint, AppSettings.smartDownloadsWifiOnly, ::hasServer)
    }

    section(SettingsPage.Content, Res.string.settings_section_content) {
        row(Res.string.settings_content_region, Res.string.settings_content_locale_hint)
    }
    section(SettingsPage.Storage, Res.string.song_cache_section) {
        row(Res.string.song_cache_server, Res.string.song_cache_hint) { it.core.features.get<io.sonora.core.spi.StreamCacheFeature>() != null }
        row(Res.string.song_cache_youtube, Res.string.song_cache_hint) { it.playerCache != null }
    }
    section(SettingsPage.Storage, Res.string.storage_title, { it.measureStorage != null }) {}

    val about = SettingsPage.About
    section(about, Res.string.settings_section_about) {
        row(Res.string.settings_auto_update, Res.string.settings_auto_update_hint, AppSettings.autoDownloadUpdates) { it.updates != null }
        row(Res.string.settings_source_code)
        row(Res.string.settings_terms)
        row(Res.string.settings_licenses)
        row(Res.string.intro_settings_title, Res.string.intro_settings_hint) { it.firstRunIntro }
        row(Res.string.app_log_title) { it.logStore != null }
    }
}

internal class SectionScope(
    private val page: SettingsPage,
    private val section: StringResource,
    private val sectionShown: (AppGraph) -> Boolean,
    private val rows: MutableList<CatalogRow>,
) {
    fun row(
        title: StringResource,
        hint: StringResource? = null,
        toggle: BoolSetting? = null,
        shown: (AppGraph) -> Boolean = { true },
    ) {
        rows += CatalogRow(page, title, hint, section, toggle) { sectionShown(it) && shown(it) }
    }
}

private fun hasSonoraEngine(graph: AppGraph): Boolean = graph.core.features.get<io.sonora.core.spi.SonoraEngineFeature>() != null

private fun drawsWaveforms(graph: AppGraph): Boolean =
    graph.core.features.get<WaveformFeature>() != null && SeekStyle.of(graph.settings.flow(AppSettings.playerSeekStyle).value) == SeekStyle.Bars
