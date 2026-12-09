package io.ymusic.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_back
import io.ymusic.ui.resources.home_size
import io.ymusic.ui.resources.home_spacing
import io.ymusic.ui.resources.personalization
import io.ymusic.ui.resources.personalization_covers
import io.ymusic.ui.resources.personalization_home
import io.ymusic.ui.resources.personalization_home_blocks_hint
import io.ymusic.ui.resources.settings_bottom_bar_page
import io.ymusic.ui.resources.settings_cover_favorite
import io.ymusic.ui.resources.settings_cover_favorite_hint
import io.ymusic.ui.resources.settings_cover_rating
import io.ymusic.ui.resources.settings_cover_rating_hint
import io.ymusic.ui.resources.settings_section_auto
import io.ymusic.ui.resources.settings_section_menus
import io.ymusic.ui.resources.settings_section_player_look
import io.ymusic.ui.resources.settings_section_swipe
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private enum class PersonalizationTab(val label: StringResource) {
    Home(Res.string.personalization_home),
    Player(Res.string.settings_section_player_look),
    Menus(Res.string.settings_section_menus),
    Auto(Res.string.settings_section_auto),
}

/** Every setting of how the app looks and is laid out, a tab per area: Home, Now Playing, menus, Android Auto. */
@Composable
internal fun PersonalizationDialog(graph: AppGraph, onDismiss: () -> Unit) {
    val tabs = PersonalizationTab.entries.filter { it != PersonalizationTab.Auto || graph.carBrowser }
    var tab by rememberSaveable { mutableStateOf(PersonalizationTab.Home) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.cd_back)) }
                    Text(stringResource(Res.string.personalization), style = MaterialTheme.typography.titleLarge)
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(PaddingValues(horizontal = 16.dp, vertical = 8.dp)),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tabs.forEach { AppChip(stringResource(it.label), selected = it == tab) { tab = it } }
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    when (tab) {
                        PersonalizationTab.Home -> HomeLookRows(graph)
                        PersonalizationTab.Player -> SettingsSection(Res.string.settings_section_player_look) { PlayerLookRows(graph) }
                        PersonalizationTab.Menus -> {
                            val menuSections = moreSections(listedSections(false, graph.guest, graph.openDonation != null, graph.connectTransport != null))
                            SettingsSection(Res.string.settings_section_menus) {
                                if (platformUsesTouch) BottomBarPageRow(graph, menuSections)
                                MenuSettingsRows(graph, menuSections)
                            }
                            if (platformUsesTouch) SettingsSection(Res.string.settings_section_swipe) { SwipeSettingsRows(graph) }
                        }
                        PersonalizationTab.Auto -> SettingsSection(Res.string.settings_section_auto) { io.ymusic.ui.auto.AutoSettingsRows(graph) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeLookRows(graph: AppGraph) {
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
        Text(
            stringResource(Res.string.personalization_home_blocks_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        )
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
