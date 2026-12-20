package io.sonora.ui.settings.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.spi.server.ServerAccount
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.PageNotice
import io.sonora.ui.widgets.PageNoticeAction
import io.sonora.ui.widgets.SheetSectionLabel
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppTextField
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.DrawerSource
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_back
import io.ymusic.ui.resources.cd_clear
import io.ymusic.ui.resources.settings_search_count
import io.ymusic.ui.resources.settings_search_hint
import io.ymusic.ui.resources.settings_search_in_sources
import io.ymusic.ui.resources.settings_search_music
import io.ymusic.ui.resources.settings_search_none
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Search of the settings over the app: the rows of every page and every source that match, the path above each
 * title, a switch flipped in place; another result opens its page through [onOpen]. With nothing found,
 * [onSearchMusic] takes the words to the music search.
 */
@Composable
internal fun SettingsSearchPage(
    graph: AppGraph,
    sources: List<DrawerSource>,
    servers: List<ServerAccount>,
    onOpen: (SettingsTarget) -> Unit,
    onSearchMusic: (String) -> Unit,
    onClose: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val hits = rememberSettingsHits(graph, sources, servers)
    val found = remember(hits, query) { hits.matching(query) }
    Surface(Modifier.fillMaxSize(), color = DesignColors.Surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.cd_back)) }
                AppTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = stringResource(Res.string.settings_search_hint),
                    modifier = Modifier.weight(1f),
                    autoFocus = true,
                )
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Symbols.Default.Close, stringResource(Res.string.cd_clear)) }
                }
            }
            val words = query.trim()
            when {
                words.isEmpty() -> Unit
                found.isEmpty() -> PageNotice(
                    Symbols.Outlined.Search,
                    stringResource(Res.string.settings_search_none, words),
                    modifier = Modifier.weight(1f),
                    tertiary = PageNoticeAction(stringResource(Res.string.settings_search_music, words)) { onSearchMusic(words) },
                )
                else -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = DesignSpacing.SettingsSectionGap)) {
                    val (inSources, inSettings) = found.partition { it.fromSources }
                    if (inSettings.isNotEmpty()) {
                        SheetSectionLabel(pluralStringResource(Res.plurals.settings_search_count, inSettings.size, inSettings.size))
                        HitList(inSettings, onOpen)
                    }
                    if (inSources.isNotEmpty()) {
                        SheetSectionLabel(stringResource(Res.string.settings_search_in_sources))
                        HitList(inSources, onOpen)
                    }
                }
            }
        }
    }
}

@Composable
private fun HitList(hits: List<SettingsHit>, onOpen: (SettingsTarget) -> Unit) {
    SegmentedList(Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.SettingsCardInset)) {
        hits.forEach { hit -> HitRow(hit, onOpen) }
    }
}

@Composable
private fun HitRow(hit: SettingsHit, onOpen: (SettingsTarget) -> Unit) {
    val toggle = hit.toggle
    if (toggle == null) {
        ListTile(hit.title, supporting = hit.summary, icon = hit.icon, overline = hit.path, trailing = { ListTileChevron() }, onClick = { onOpen(hit.target) })
        return
    }
    val scope = rememberCoroutineScope()
    val checked by toggle.checked.collectAsStateWithLifecycle()
    ListTile(
        hit.title,
        supporting = hit.summary,
        icon = hit.icon,
        overline = hit.path,
        trailing = { CompactSwitch(checked) },
        onClick = { scope.launch { toggle.set(!checked) } },
    )
}
