package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.home.HomeBlockOffer
import io.sonora.ui.home.HomeLayoutSheet
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_size
import io.ymusic.ui.resources.home_spacing
import io.ymusic.ui.resources.personalization_covers
import io.ymusic.ui.resources.personalization_home
import io.ymusic.ui.resources.personalization_home_blocks
import io.ymusic.ui.resources.personalization_home_blocks_hint
import io.ymusic.ui.resources.settings_bottom_bar_page
import io.ymusic.ui.resources.settings_cover_favorite
import io.ymusic.ui.resources.settings_cover_favorite_hint
import io.ymusic.ui.resources.settings_cover_rating
import io.ymusic.ui.resources.settings_cover_rating_hint
import io.ymusic.ui.resources.settings_section_auto
import io.ymusic.ui.resources.settings_section_menus
import io.ymusic.ui.resources.settings_section_player_look
import io.ymusic.ui.resources.settings_section_queue_swipe
import io.ymusic.ui.resources.settings_section_swipe
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Every setting of how the app is laid out: Home, covers, Now Playing, menus, swipes, Android Auto. */
@Composable
internal fun PersonalizationSections(graph: AppGraph, homeBlocks: @Composable () -> HomeBlockOffer) {
    HomeLookRows(graph, homeBlocks)
    SettingsSection(Res.string.settings_section_player_look) { PlayerLookRows(graph) }
    val menuSections = moreSections(listedSections(graph.guest, featurePage(graph, CONNECT_PAGE) != null))
    SettingsSection(Res.string.settings_section_menus) {
        if (platformUsesTouch) BottomBarPageRow(graph, menuSections)
        MenuSettingsRows(graph, menuSections)
    }
    if (platformUsesTouch) {
        SettingsSection(Res.string.settings_section_swipe) { SwipeSettingsRows(graph) }
        SettingsSection(Res.string.settings_section_queue_swipe) { QueueSwipeSettingsRows(graph) }
    }
    if (graph.carBrowser) SettingsSection(Res.string.settings_section_auto) { io.ymusic.ui.auto.AutoSettingsRows(graph) }
}

@Composable
private fun HomeLookRows(graph: AppGraph, homeBlocks: @Composable () -> HomeBlockOffer) {
    val scope = rememberCoroutineScope()
    val size by remember(graph) { graph.settings.flow(AppSettings.homeSize) }.collectAsStateWithLifecycle()
    val spacing by remember(graph) { graph.settings.flow(AppSettings.homeSpacing) }.collectAsStateWithLifecycle()
    SettingsSection(Res.string.personalization_home) {
        ChoiceRow(Res.string.home_size, HomeSize.of(size), HomeSize.entries, { stringResource(it.label) }) {
            scope.launch { graph.settings.put(AppSettings.homeSize, it.key) }
        }
        ChoiceRow(Res.string.home_spacing, HomeSpacing.of(spacing), HomeSpacing.entries, { stringResource(it.label) }) {
            scope.launch { graph.settings.put(AppSettings.homeSpacing, it.key) }
        }
        var open by remember { mutableStateOf(false) }
        ListTile(
            stringResource(Res.string.personalization_home_blocks),
            supporting = stringResource(Res.string.personalization_home_blocks_hint),
            trailing = { ListTileChevron() },
            onClick = { open = true },
        )
        if (open) HomeLayoutSheet(graph, homeBlocks()) { open = false }
    }
    SettingsSection(Res.string.personalization_covers) {
        ToggleRow(graph, AppSettings.coverFavoriteBadge, Res.string.settings_cover_favorite, Res.string.settings_cover_favorite_hint)
        ToggleRow(graph, AppSettings.coverRatingStars, Res.string.settings_cover_rating, Res.string.settings_cover_rating_hint)
    }
}

@Composable
private fun BottomBarPageRow(graph: AppGraph, sections: List<AppSection>) {
    val scope = rememberCoroutineScope()
    val stored by remember(graph) { graph.settings.flow(AppSettings.bottomBarPage) }.collectAsStateWithLifecycle()
    val current = bottomBarSection(stored, sections) ?: return
    ChoiceRow(Res.string.settings_bottom_bar_page, current, sections, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.bottomBarPage, it.key) }
    }
}
