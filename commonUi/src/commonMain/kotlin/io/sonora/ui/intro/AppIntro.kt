package io.sonora.ui.intro

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.BiasAlignment
import io.sonora.ui.widgets.IntroPage
import io.sonora.ui.widgets.IntroPager
import io.sonora.ui.widgets.IntroPill
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.BrandIcons
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.intro_devices_body
import io.ymusic.ui.resources.intro_devices_title
import io.ymusic.ui.resources.intro_home_body
import io.ymusic.ui.resources.intro_home_title
import io.ymusic.ui.resources.intro_library_body
import io.ymusic.ui.resources.intro_library_title
import io.ymusic.ui.resources.intro_next
import io.ymusic.ui.resources.intro_pill_albums
import io.ymusic.ui.resources.intro_pill_artists
import io.ymusic.ui.resources.intro_pill_customize
import io.ymusic.ui.resources.intro_pill_device
import io.ymusic.ui.resources.intro_pill_genres
import io.ymusic.ui.resources.intro_pill_mixes
import io.ymusic.ui.resources.intro_pill_new
import io.ymusic.ui.resources.intro_pill_other_sonora
import io.ymusic.ui.resources.intro_pill_playlists
import io.ymusic.ui.resources.intro_pill_podcasts
import io.ymusic.ui.resources.intro_pill_recent
import io.ymusic.ui.resources.intro_pill_remote
import io.ymusic.ui.resources.intro_pill_songs
import io.ymusic.ui.resources.intro_pill_together
import io.ymusic.ui.resources.intro_player_body
import io.ymusic.ui.resources.intro_player_title
import io.ymusic.ui.resources.intro_skip
import io.ymusic.ui.resources.intro_sources_body
import io.ymusic.ui.resources.intro_sources_title
import io.ymusic.ui.resources.intro_start
import org.jetbrains.compose.resources.stringResource

/** Opens the quick tour again; null where the shell does not offer it. */
internal val LocalIntroOpener = compositionLocalOf<(() -> Unit)?> { null }

private const val INTRO_UNDECIDED = 0
private const val INTRO_PENDING = 1
private const val INTRO_DONE = 2

/** Whether the quick tour opens at this launch: only a new install's, until it is finished or skipped. */
internal fun introPending(settings: SettingsStore): Boolean = when (settings.flow(AppSettings.introState).value) {
    INTRO_PENDING -> true
    INTRO_UNDECIDED -> settings.startedEmpty
    else -> false
}

/** Records the first decision, so an install that predates the tour never sees it and a new one keeps it until done. */
internal suspend fun recordIntroDecision(settings: SettingsStore) {
    if (settings.flow(AppSettings.introState).value == INTRO_UNDECIDED) {
        settings.put(AppSettings.introState, if (settings.startedEmpty) INTRO_PENDING else INTRO_DONE)
    }
}

internal suspend fun finishIntro(settings: SettingsStore) {
    settings.put(AppSettings.introState, INTRO_DONE)
}

private fun at(x: Float, y: Float) = BiasAlignment(x, y)

/** Sonora's quick tour: sources, Home, Library and Search, the player, devices. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppIntro(onDone: () -> Unit) {
    val pages = listOf(
        IntroPage(
            MaterialShapes.Cookie9Sided,
            Symbols.Outlined.LibraryMusic,
            stringResource(Res.string.intro_sources_title),
            stringResource(Res.string.intro_sources_body),
            listOf(
                IntroPill(BrandIcons.Navidrome.mono, "Navidrome", at(-0.85f, -0.75f)),
                IntroPill(BrandIcons.Jellyfin.mono, "Jellyfin", at(0.85f, -0.9f)),
                IntroPill(Symbols.Outlined.PhoneAndroid, stringResource(Res.string.intro_pill_device), at(-1f, 0.4f)),
                IntroPill(Symbols.Outlined.Podcasts, stringResource(Res.string.intro_pill_podcasts), at(1f, 0.1f)),
                IntroPill(BrandIcons.YouTube.mono, "YouTube", at(0.7f, 0.95f)),
            ),
        ),
        IntroPage(
            MaterialShapes.Clover4Leaf,
            Symbols.Outlined.Home,
            stringResource(Res.string.intro_home_title),
            stringResource(Res.string.intro_home_body),
            listOf(
                IntroPill(Symbols.Default.AutoAwesome, stringResource(Res.string.intro_pill_mixes), at(-0.9f, -0.7f)),
                IntroPill(Symbols.Outlined.History, stringResource(Res.string.intro_pill_recent), at(0.9f, -0.8f)),
                IntroPill(Symbols.Outlined.NewReleases, stringResource(Res.string.intro_pill_new), at(-1f, 0.55f)),
                IntroPill(Symbols.Default.Tune, stringResource(Res.string.intro_pill_customize), at(0.85f, 0.75f)),
            ),
        ),
        IntroPage(
            MaterialShapes.Cookie4Sided,
            Symbols.Outlined.Search,
            stringResource(Res.string.intro_library_title),
            stringResource(Res.string.intro_library_body),
            listOf(
                IntroPill(Symbols.Outlined.Album, stringResource(Res.string.intro_pill_albums), at(-0.8f, -0.8f)),
                IntroPill(Symbols.Outlined.Person, stringResource(Res.string.intro_pill_artists), at(0.85f, -0.75f)),
                IntroPill(Symbols.AutoMirrored.Outlined.QueueMusic, stringResource(Res.string.intro_pill_playlists), at(-0.95f, 0.55f)),
                IntroPill(Symbols.Default.Category, stringResource(Res.string.intro_pill_genres), at(0.85f, 0.5f)),
                IntroPill(Symbols.Outlined.MusicNote, stringResource(Res.string.intro_pill_songs), at(0f, 1f)),
            ),
        ),
        IntroPage(
            MaterialShapes.Sunny,
            Symbols.Default.PlayArrow,
            stringResource(Res.string.intro_player_title),
            stringResource(Res.string.intro_player_body),
            listOf(
                IntroPill(Symbols.Outlined.FavoriteBorder, null, at(-0.75f, -0.65f)),
                IntroPill(Symbols.Outlined.Lyrics, null, at(0.8f, -0.7f)),
                IntroPill(Symbols.Outlined.Schedule, null, at(-0.85f, 0.55f)),
                IntroPill(Symbols.AutoMirrored.Outlined.QueueMusic, null, at(0.9f, 0.5f)),
                IntroPill(Symbols.Outlined.MoreHoriz, null, at(0f, 1f)),
            ),
        ),
        IntroPage(
            MaterialShapes.Cookie6Sided,
            Symbols.Outlined.Devices,
            stringResource(Res.string.intro_devices_title),
            stringResource(Res.string.intro_devices_body),
            listOf(
                IntroPill(Symbols.Default.CastConnected, "Chromecast", at(-0.9f, -0.75f)),
                IntroPill(Symbols.Outlined.Speaker, stringResource(Res.string.intro_pill_other_sonora), at(0.9f, -0.85f)),
                IntroPill(Symbols.Outlined.Groups, stringResource(Res.string.intro_pill_together), at(-1f, 0.6f)),
                IntroPill(Symbols.Outlined.PhoneAndroid, stringResource(Res.string.intro_pill_remote), at(0.95f, 0.75f)),
            ),
        ),
    )
    IntroPager(
        pages = pages,
        nextLabel = stringResource(Res.string.intro_next),
        finishLabel = stringResource(Res.string.intro_start),
        skipLabel = stringResource(Res.string.intro_skip),
        onDone = onDone,
    )
}
