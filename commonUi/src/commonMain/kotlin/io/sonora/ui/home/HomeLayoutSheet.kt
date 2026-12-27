package io.sonora.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.ListenBrainzLogo
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ChecklistStyle
import io.ymusic.ui.ConnectedChoice
import io.ymusic.ui.HomeBlock
import io.ymusic.ui.HomeBlockSource
import io.ymusic.ui.HomeItemChoices
import io.ymusic.ui.HomeLayoutEntry
import io.ymusic.ui.HomeRowChoices
import io.ymusic.ui.HomeSize
import io.ymusic.ui.HomeSpacing
import io.ymusic.ui.ReorderableChecklist
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.parseHomeLayout
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_all_sources
import io.ymusic.ui.resources.home_appearance
import io.ymusic.ui.resources.home_block_items
import io.ymusic.ui.resources.home_block_rows
import io.ymusic.ui.resources.home_customize
import io.ymusic.ui.resources.home_done
import io.ymusic.ui.resources.home_drag_hint
import io.ymusic.ui.resources.home_items_count
import io.ymusic.ui.resources.home_rows_count
import io.ymusic.ui.resources.home_shelves
import io.ymusic.ui.resources.home_size
import io.ymusic.ui.resources.home_spacing
import io.ymusic.ui.resources.sound_reset
import io.ymusic.ui.stored
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Personalize Home: the size and spacing of every shelf, then the blocks of the [available] sources (each with its
 * name and [icon]) in the stored order, each switched on or off; a shelf's line of options opens its count and rows.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun HomeLayoutSheet(
    graph: AppGraph,
    available: Map<HomeBlockSource, String?>,
    icon: (HomeBlockSource) -> ImageVector?,
    offered: (HomeBlock) -> Boolean,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val stored by remember(graph) { graph.settings.flow(AppSettings.homeLayout) }.collectAsStateWithLifecycle()
    val all = remember(stored) { parseHomeLayout(stored) }
    val list = remember(all, available.keys) { all.filter { it.block.source in available.keys && offered(it.block) } }
    val size by remember(graph) { graph.settings.flow(AppSettings.homeSize) }.collectAsStateWithLifecycle()
    val spacing by remember(graph) { graph.settings.flow(AppSettings.homeSpacing) }.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf<HomeBlock?>(null) }
    fun save(next: List<HomeLayoutEntry>) {
        // Blocks of inactive sources keep their state, after the arranged ones.
        val rest = all.filter { entry -> next.none { it.block == entry.block } }
        scope.launch { graph.settings.put(AppSettings.homeLayout, (next + rest).stored()) }
    }
    SonoraSheet(onDismiss = onDismiss) {
        Column(Modifier.navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.home_customize), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    scope.launch {
                        graph.settings.put(AppSettings.homeLayout, "")
                        graph.settings.put(AppSettings.homeSize, AppSettings.homeSize.default)
                        graph.settings.put(AppSettings.homeSpacing, AppSettings.homeSpacing.default)
                    }
                }) { Text(stringResource(Res.string.sound_reset)) }
            }
            ReorderableChecklist(
                entries = list,
                key = { it.block.id },
                shown = { it.shown },
                withShown = { entry, on -> entry.copy(shown = on) },
                onChange = ::save,
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = 12.dp),
                style = ChecklistStyle.Switch,
                maxHeight = Dp.Infinity,
                header = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionLabel(stringResource(Res.string.home_appearance))
                        Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            LabeledChoice(Res.string.home_size, HomeSize.entries, HomeSize.of(size), { stringResource(it.label) }) {
                                scope.launch { graph.settings.put(AppSettings.homeSize, it.key) }
                            }
                            LabeledChoice(Res.string.home_spacing, HomeSpacing.entries, HomeSpacing.of(spacing), { stringResource(it.label) }) {
                                scope.launch { graph.settings.put(AppSettings.homeSpacing, it.key) }
                            }
                        }
                        SectionLabel(stringResource(Res.string.home_shelves) + " · " + stringResource(Res.string.home_drag_hint))
                    }
                },
                details = { entry ->
                    if (entry.shown && entry.block.shelf && expanded == entry.block) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 48.dp, end = 8.dp, bottom = 8.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LabeledChoice(Res.string.home_block_items, HomeItemChoices, entry.items, { it.toString() }) { items ->
                                save(list.map { if (it.block == entry.block) it.copy(items = items) else it })
                            }
                            LabeledChoice(Res.string.home_block_rows, HomeRowChoices, entry.rows, { it.toString() }) { rows ->
                                save(list.map { if (it.block == entry.block) it.copy(rows = rows) else it })
                            }
                        }
                    }
                },
            ) { entry ->
                val faded = Modifier.alpha(if (entry.shown) 1f else 0.5f)
                Box(
                    faded.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        blockIcon(entry.block, icon),
                        null,
                        Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text(
                        stringResource(entry.block.title),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = faded,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                        Text(
                            sourceName(entry.block, available),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (entry.shown && entry.block.shelf) {
                            ShelfOptions(entry, expanded == entry.block) {
                                expanded = if (expanded == entry.block) null else entry.block
                            }
                        }
                    }
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
                Text(stringResource(Res.string.home_done))
            }
        }
    }
}

private fun blockIcon(block: HomeBlock, icon: (HomeBlockSource) -> ImageVector?): ImageVector = when (block) {
    HomeBlock.ListenBrainz, HomeBlock.ListenBrainzArtists -> ListenBrainzLogo.mono
    else -> icon(block.source) ?: Symbols.Default.AutoAwesome
}

@Composable
private fun sourceName(block: HomeBlock, available: Map<HomeBlockSource, String?>): String = when (block) {
    HomeBlock.ListenBrainz, HomeBlock.ListenBrainzArtists -> "ListenBrainz"
    else -> available[block.source] ?: stringResource(Res.string.home_all_sources)
}

/** "12 items · 1 row ▾", the toggle of a shelf's own options. */
@Composable
private fun ShelfOptions(entry: HomeLayoutEntry, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onToggle).padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(Res.plurals.home_items_count, entry.items, entry.items) + " · " +
                pluralStringResource(Res.plurals.home_rows_count, entry.rows, entry.rows),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        Icon(
            Symbols.Default.ExpandMore,
            null,
            Modifier.size(16.dp).graphicsLayer { rotationZ = if (open) 180f else 0f },
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, top = 8.dp),
    )
}

/** A small title over a row of connected choices. */
@Composable
private fun <T> LabeledChoice(title: StringResource, options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ConnectedChoice(options, selected, label, Modifier.fillMaxWidth(), PaddingValues(horizontal = 8.dp), onSelect = onSelect)
    }
}
