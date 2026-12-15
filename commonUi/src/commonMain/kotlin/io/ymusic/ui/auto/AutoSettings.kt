package io.ymusic.ui.auto

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.widgets.ArrangeDetails
import io.sonora.ui.widgets.ArrangeOptionLine
import io.sonora.ui.widgets.ArrangeSheet
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.sonora.ui.widgets.ListTileTitleStyle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ConnectedChoice
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.ToggleRow
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.auto_view_automatic
import io.ymusic.ui.resources.lib_view_grid
import io.ymusic.ui.resources.lib_view_list
import io.ymusic.ui.resources.settings_auto_home
import io.ymusic.ui.resources.settings_auto_lyric_line
import io.ymusic.ui.resources.settings_auto_lyric_line_hint
import io.ymusic.ui.resources.settings_auto_search
import io.ymusic.ui.resources.settings_auto_search_hint
import io.ymusic.ui.resources.settings_auto_tabs
import io.ymusic.ui.resources.settings_auto_tabs_hint
import io.ymusic.ui.resources.settings_auto_voice
import io.ymusic.ui.resources.settings_auto_voice_hint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The Android Auto settings: which tabs and Home shelves the car shows, and where voice requests look. */
@Composable
internal fun AutoSettingsRows(graph: AppGraph) {
    val settings = graph.settings
    val version by remember(settings) { AutoConfig.changes(settings) }.collectAsStateWithLifecycle(null)
    val tabs = remember(version) { AutoConfig.tabs(settings) }
    val home = remember(version) { AutoConfig.homeSections(settings) }
    val voice = remember(version) { AutoConfig.voiceSources(settings) }
    val search = remember(version) { AutoConfig.searchSources(settings) }
    val views = remember(version) { AutoConfig.views(settings) }
    val scope = rememberCoroutineScope()
    val viewLabel: @Composable (AutoView) -> String = { view ->
        stringResource(
            when (view) {
                AutoView.Automatic -> Res.string.auto_view_automatic
                AutoView.Grid -> Res.string.lib_view_grid
                AutoView.List -> Res.string.lib_view_list
            },
        )
    }
    OrderedChoiceRow(
        settings,
        Res.string.settings_auto_tabs,
        Res.string.settings_auto_tabs_hint,
        tabs,
        AutoConfig::putTabs,
        optionLabel = { tab -> viewLabel(views[tab] ?: AutoView.Automatic) },
    ) { tab ->
        ConnectedChoice(
            AutoView.entries,
            views[tab] ?: AutoView.Automatic,
            label = viewLabel,
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) { view -> scope.launch { AutoConfig.putView(settings, tab, view) } }
    }
    OrderedChoiceRow(settings, Res.string.settings_auto_home, null, home, AutoConfig::putHomeSections)
    OrderedChoiceRow(settings, Res.string.settings_auto_voice, Res.string.settings_auto_voice_hint, voice, AutoConfig::putVoiceSources)
    OrderedChoiceRow(settings, Res.string.settings_auto_search, Res.string.settings_auto_search_hint, search, AutoConfig::putSearchSources)
    ToggleRow(graph, AppSettings.sessionLyricLine, Res.string.settings_auto_lyric_line, Res.string.settings_auto_lyric_line_hint)
}

/** A row naming the choices that are on, in order; tapping it opens the [ArrangeSheet] to switch and reorder them. */
@Composable
private fun <T : AutoChoice> OrderedChoiceRow(
    settings: SettingsStore,
    title: StringResource,
    hint: StringResource?,
    list: List<Toggled<T>>,
    put: suspend (SettingsStore, List<Toggled<T>>) -> Unit,
    optionLabel: (@Composable (T) -> String)? = null,
    optionPicker: (@Composable (T) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<String?>(null) }
    val summary = list.filter { it.on }.map { stringResource(it.item.label) }.joinToString(", ")
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { open = true }
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
    ) {
        Text(stringResource(title), style = ListTileTitleStyle)
        Text(
            summary,
            style = ListTileSupportingStyle,
            modifier = Modifier.padding(top = DesignSpacing.Space2),
        )
    }
    if (!open) return
    ArrangeSheet(
        title = stringResource(title),
        entries = list,
        key = { it.item.key },
        shown = { it.on },
        withShown = { entry, on -> entry.copy(on = on) },
        onChange = { next -> scope.launch { put(settings, next) } },
        onDismiss = { open = false },
        hint = hint?.let { stringResource(it) },
        subline = optionLabel?.let { option ->
            { entry ->
                if (entry.on) {
                    ArrangeOptionLine(option(entry.item), expanded == entry.item.key) {
                        expanded = if (expanded == entry.item.key) null else entry.item.key
                    }
                }
            }
        },
        details = optionPicker?.let { picker -> { entry -> if (entry.on && expanded == entry.item.key) ArrangeDetails { picker(entry.item) } } },
    ) { entry -> stringResource(entry.item.label) }
}
