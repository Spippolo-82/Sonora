package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_move_down
import io.ymusic.ui.resources.cd_move_up
import io.ymusic.ui.resources.dialog_ok
import io.ymusic.ui.resources.discover_for_you
import io.ymusic.ui.resources.discover_yt_music
import io.ymusic.ui.resources.home_block_showcase
import io.ymusic.ui.resources.home_block_yt_shortcuts
import io.ymusic.ui.resources.home_customize
import io.ymusic.ui.resources.home_customize_hint
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.local_home_recent
import io.ymusic.ui.resources.podcast_latest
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
) {
    Showcase("showcase", HomeBlockSource.Mixed, Res.string.home_block_showcase, true),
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
    YouTubeShortcuts("yt.shortcuts", HomeBlockSource.YouTube, Res.string.home_block_yt_shortcuts, true),
}

internal data class HomeLayoutEntry(val block: HomeBlock, val shown: Boolean)

/** The stored order ("id" shown, "-id" hidden), then any block it does not name, in its default place and state. */
internal fun parseHomeLayout(stored: String): List<HomeLayoutEntry> {
    val named = stored.split(',').mapNotNull { token ->
        val hidden = token.startsWith('-')
        val id = token.removePrefix("-")
        HomeBlock.entries.firstOrNull { it.id == id }?.let { HomeLayoutEntry(it, !hidden) }
    }.distinctBy { it.block }
    val missing = HomeBlock.entries.filter { block -> named.none { it.block == block } }
    return named + missing.map { HomeLayoutEntry(it, it.shownByDefault) }
}

private fun List<HomeLayoutEntry>.stored(): String = joinToString(",") { if (it.shown) it.block.id else "-" + it.block.id }

/**
 * The blocks the user can arrange: those of the [available] sources (each with its name), in the stored order. A row
 * moves by dragging its handle, or by its arrows from a keyboard or a screen reader.
 */
@Composable
internal fun HomeLayoutDialog(graph: AppGraph, available: Map<HomeBlockSource, String?>, offered: (HomeBlock) -> Boolean, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val stored by remember(graph) { graph.settings.flow(AppSettings.homeLayout) }.collectAsStateWithLifecycle()
    val all = remember(stored) { parseHomeLayout(stored) }
    var list by remember(all, available.keys) { mutableStateOf(all.filter { it.block.source in available.keys && offered(it.block) }) }
    fun save(next: List<HomeLayoutEntry>) {
        list = next
        // Blocks of inactive sources keep their state, after the arranged ones.
        val rest = all.filter { entry -> next.none { it.block == entry.block } }
        scope.launch { graph.settings.put(AppSettings.homeLayout, (next + rest).stored()) }
    }
    val listState = rememberLazyListState()
    val dragState = rememberReorderDragState(listState, indexOffset = 1) { from, to -> list = list.moved(from, to) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_ok)) } },
        dismissButton = {
            TextButton(onClick = { scope.launch { graph.settings.put(AppSettings.homeLayout, "") } }) {
                Text(stringResource(Res.string.sound_reset))
            }
        },
        title = { Text(stringResource(Res.string.home_customize)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 520.dp), state = listState) {
                item { Text(stringResource(Res.string.home_customize_hint), modifier = Modifier.padding(bottom = 8.dp)) }
                itemsIndexed(list, key = { _, entry -> entry.block.id }) { index, entry ->
                    val dragging = dragState.draggingIndex == index
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { translationY = if (dragging) dragState.dragOffset else 0f }
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                            .toggleable(value = entry.shown, role = Role.Checkbox) { on ->
                                save(list.toMutableList().also { it[index] = entry.copy(shown = on) })
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Symbols.Default.DragHandle,
                            null,
                            Modifier
                                .padding(start = 4.dp)
                                .size(24.dp)
                                // Keyed by the block, not its index: a swap moves the row and must not restart the gesture.
                                .pointerInput(dragState, entry.block) {
                                    detectDragGestures(
                                        onDragStart = { dragState.start(list.indexOfFirst { it.block == entry.block }) },
                                        onDragEnd = {
                                            dragState.end()
                                            save(list)
                                        },
                                        onDragCancel = {
                                            dragState.end()
                                            save(list)
                                        },
                                    ) { change, amount ->
                                        change.consume()
                                        dragState.drag(amount.y)
                                    }
                                },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Checkbox(checked = entry.shown, onCheckedChange = null)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(entry.block.title), style = MaterialTheme.typography.bodyLarge)
                            available[entry.block.source]?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { save(list.moved(index, index - 1)) }, enabled = index > 0) {
                            Icon(Symbols.Default.ArrowUpward, stringResource(Res.string.cd_move_up))
                        }
                        IconButton(onClick = { save(list.moved(index, index + 1)) }, enabled = index < list.lastIndex) {
                            Icon(Symbols.Default.ArrowDownward, stringResource(Res.string.cd_move_down))
                        }
                    }
                }
            }
        },
    )
}

private fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().also { it.add(to, it.removeAt(from)) }
