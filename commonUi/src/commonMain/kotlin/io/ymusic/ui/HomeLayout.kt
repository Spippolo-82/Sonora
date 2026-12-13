package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_ok
import io.ymusic.ui.resources.discover_for_you
import io.ymusic.ui.resources.discover_yt_music
import io.ymusic.ui.resources.home_block_items
import io.ymusic.ui.resources.home_block_rows
import io.ymusic.ui.resources.home_block_showcase
import io.ymusic.ui.resources.home_block_yt_shortcuts
import io.ymusic.ui.resources.home_customize
import io.ymusic.ui.resources.home_customize_hint
import io.ymusic.ui.resources.home_playlists
import io.ymusic.ui.resources.home_size
import io.ymusic.ui.resources.home_spacing
import io.ymusic.ui.resources.lb_artists
import io.ymusic.ui.resources.lb_playlists
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.local_home_recent
import io.ymusic.ui.resources.podcast_latest
import io.ymusic.ui.resources.quick_mixes
import io.ymusic.ui.resources.server_home_most_played
import io.ymusic.ui.resources.server_home_random
import io.ymusic.ui.resources.server_home_recent
import io.ymusic.ui.resources.server_home_starred
import io.ymusic.ui.resources.sound_reset
import io.ymusic.ui.resources.tab_music
import io.ymusic.ui.resources.ytmusic_tab_charts
import io.ymusic.ui.resources.ytmusic_tab_explore
import io.ymusic.ui.resources.ytmusic_tab_new_releases
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Where a [HomeBlock]'s content comes from; [Mixed] draws from every source. */
internal enum class HomeBlockSource { Mixed, Server, Local, Podcasts, YouTube }

/** One shelf of the merged Home; [id] is its stable name in [AppSettings.homeLayout]. */
internal enum class HomeBlock(
    val id: String,
    val source: HomeBlockSource,
    val title: StringResource,
    val shownByDefault: Boolean,
    val youtubeTab: DiscoverTab? = null,
    /** Whether the block is a shelf of cards, whose count and rows the user sets. */
    val shelf: Boolean = true,
) {
    Showcase("showcase", HomeBlockSource.Mixed, Res.string.home_block_showcase, true, shelf = false),
    QuickMixes("quick_mixes", HomeBlockSource.Mixed, Res.string.quick_mixes, true, shelf = false),
    Playlists("playlists", HomeBlockSource.Mixed, Res.string.home_playlists, true),
    ListenBrainzArtists("listenbrainz.artists", HomeBlockSource.Mixed, Res.string.lb_artists, true),
    ListenBrainz("listenbrainz.playlists", HomeBlockSource.Mixed, Res.string.lb_playlists, true),
    ServerRecent("server.recent", HomeBlockSource.Server, Res.string.server_home_recent, true),
    ServerMostPlayed("server.most_played", HomeBlockSource.Server, Res.string.server_home_most_played, true),
    ServerRecentlyPlayed("server.recently_played", HomeBlockSource.Server, Res.string.lib_recently_played, false),
    ServerStarred("server.starred", HomeBlockSource.Server, Res.string.server_home_starred, false),
    ServerRandom("server.random", HomeBlockSource.Server, Res.string.server_home_random, false),
    LocalRecent("local.recent", HomeBlockSource.Local, Res.string.local_home_recent, true),
    PodcastLatest("podcasts.latest", HomeBlockSource.Podcasts, Res.string.podcast_latest, true),
    YouTubeForYou("yt.home", HomeBlockSource.YouTube, Res.string.discover_for_you, true, DiscoverTab.Home),
    YouTubeMusic("yt.music", HomeBlockSource.YouTube, Res.string.tab_music, true, DiscoverTab.Music),
    YouTubeMusicHome("yt.music_home", HomeBlockSource.YouTube, Res.string.discover_yt_music, false, DiscoverTab.MusicHome),
    YouTubeExplore("yt.explore", HomeBlockSource.YouTube, Res.string.ytmusic_tab_explore, false, DiscoverTab.Explore),
    YouTubeNewReleases("yt.new_releases", HomeBlockSource.YouTube, Res.string.ytmusic_tab_new_releases, false, DiscoverTab.NewReleases),
    YouTubeCharts("yt.charts", HomeBlockSource.YouTube, Res.string.ytmusic_tab_charts, false, DiscoverTab.Charts),
    YouTubeShortcuts("yt.shortcuts", HomeBlockSource.YouTube, Res.string.home_block_yt_shortcuts, true, shelf = false),
}

internal val HomeItemChoices = listOf(6, 12, 18, 24)
internal val HomeRowChoices = listOf(1, 2, 3)

internal data class HomeLayoutEntry(val block: HomeBlock, val shown: Boolean, val items: Int = 12, val rows: Int = 1)

/**
 * The stored order ("id" shown, "-id" hidden, either with an optional "/items/rows"); a block it does not name joins
 * after the one it follows by default, in its default state.
 */
internal fun parseHomeLayout(stored: String): List<HomeLayoutEntry> {
    val named = stored.split(',').mapNotNull { token ->
        val hidden = token.startsWith('-')
        val parts = token.removePrefix("-").split('/')
        val items = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, HomeItemChoices.last()) ?: 12
        val rows = parts.getOrNull(2)?.toIntOrNull()?.coerceIn(1, HomeRowChoices.last()) ?: 1
        HomeBlock.entries.firstOrNull { it.id == parts[0] }?.let { HomeLayoutEntry(it, !hidden, items, rows) }
    }.distinctBy { it.block }
    val out = named.toMutableList()
    HomeBlock.entries.forEachIndexed { index, block ->
        if (out.none { it.block == block }) {
            val after = HomeBlock.entries.take(index).lastOrNull { prior -> out.any { it.block == prior } }
            out.add(after?.let { prior -> out.indexOfFirst { it.block == prior } + 1 } ?: 0, HomeLayoutEntry(block, block.shownByDefault))
        }
    }
    return out
}

private fun List<HomeLayoutEntry>.stored(): String = joinToString(",") { entry ->
    val id = if (entry.shown) entry.block.id else "-" + entry.block.id
    if (entry.items == 12 && entry.rows == 1) id else "$id/${entry.items}/${entry.rows}"
}

/**
 * The blocks the user can arrange: those of the [available] sources (each with its name), in the stored order, under
 * the size and spacing of every shelf. A shelf's line of options opens its item count and rows.
 */
@Composable
internal fun HomeLayoutDialog(graph: AppGraph, available: Map<HomeBlockSource, String?>, offered: (HomeBlock) -> Boolean, onDismiss: () -> Unit) {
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
    AppAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_ok)) } },
        dismissButton = {
            TextButton(onClick = {
                scope.launch {
                    graph.settings.put(AppSettings.homeLayout, "")
                    graph.settings.put(AppSettings.homeSize, AppSettings.homeSize.default)
                    graph.settings.put(AppSettings.homeSpacing, AppSettings.homeSpacing.default)
                }
            }) {
                Text(stringResource(Res.string.sound_reset))
            }
        },
        title = { Text(stringResource(Res.string.home_customize)) },
        text = {
            ReorderableChecklist(
                entries = list,
                key = { it.block.id },
                shown = { it.shown },
                withShown = { entry, on -> entry.copy(shown = on) },
                onChange = ::save,
                header = {
                    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabeledChoice(Res.string.home_size, HomeSize.entries, HomeSize.of(size), { stringResource(it.label) }) {
                            scope.launch { graph.settings.put(AppSettings.homeSize, it.key) }
                        }
                        LabeledChoice(Res.string.home_spacing, HomeSpacing.entries, HomeSpacing.of(spacing), { stringResource(it.label) }) {
                            scope.launch { graph.settings.put(AppSettings.homeSpacing, it.key) }
                        }
                        Text(stringResource(Res.string.home_customize_hint), modifier = Modifier.padding(top = 8.dp))
                    }
                },
                details = { entry ->
                    if (entry.shown && entry.block.shelf && expanded == entry.block) {
                        Column(Modifier.padding(start = 56.dp, end = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Column(Modifier.weight(1f)) {
                    Text(stringResource(entry.block.title), style = MaterialTheme.typography.bodyLarge)
                    available[entry.block.source]?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (entry.shown && entry.block.shelf) {
                        val open = expanded == entry.block
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) { expanded = if (open) null else entry.block }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(Res.string.home_block_items) + " " + entry.items + " · " +
                                    stringResource(Res.string.home_block_rows) + " " + entry.rows,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                Symbols.Default.ExpandMore,
                                null,
                                Modifier.size(18.dp).graphicsLayer { rotationZ = if (open) 180f else 0f },
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
    )
}

/** A small title over a row of connected choices. */
@Composable
private fun <T> LabeledChoice(title: StringResource, options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ConnectedChoice(options, selected, label, onSelect = onSelect)
    }
}
