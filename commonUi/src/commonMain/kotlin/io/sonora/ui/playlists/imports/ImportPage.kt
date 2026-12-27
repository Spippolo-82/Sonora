package io.sonora.ui.playlists.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MenuEntry
import io.sonora.ui.library.DrillDownHeader
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.SheetSectionLabel
import io.sonora.ui.widgets.ToggleTile
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.import_afterwards
import io.ymusic.ui.resources.import_cancel
import io.ymusic.ui.resources.import_create_all
import io.ymusic.ui.resources.import_found_of
import io.ymusic.ui.resources.import_open_playlist
import io.ymusic.ui.resources.import_progress
import io.ymusic.ui.resources.import_retry
import io.ymusic.ui.resources.import_retry_hint
import io.ymusic.ui.resources.import_searched
import io.ymusic.ui.resources.import_searched_of
import io.ymusic.ui.resources.import_searching
import io.ymusic.ui.resources.import_title
import io.ymusic.ui.resources.import_to_check
import io.ymusic.ui.resources.retry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental

/** How a playlist's songs stand: [searched] so far, of which [sure], [doubtful] and [missing]. */
internal class ImportTally(val total: Int, val sure: Int, val doubtful: Int, val missing: Int) {
    val found: Int get() = sure + doubtful
    val searched: Int get() = found + missing
    val done: Boolean get() = searched == total
}

@Composable
internal fun rememberTally(import: PlaylistImport, list: ImportList): ImportTally {
    val tally by remember(import, list) {
        derivedStateOf {
            var sure = 0
            var doubtful = 0
            var missing = 0
            list.songs.forEach { song ->
                val found = import.answers[song]
                when {
                    found != null -> if (found.sure) sure++ else doubtful++
                    song in import.answers -> missing++
                }
            }
            ImportTally(list.songs.size, sure, doubtful, missing)
        }
    }
    return tally
}

/** Makes Sonora playlists out of imported ones; a failure shows in the snackbar. */
@Composable
internal fun rememberImportCreator(graph: AppGraph): (List<ImportList>, (Long) -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var busy by remember { mutableStateOf(false) }
    return { lists, then ->
        if (!busy) {
            busy = true
            scope.launch {
                try {
                    lists.forEach { then(graph.playlistImport.create(it)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    graph.logger?.fork("playlist-import")?.captureUnlessEnvironmental(TechnicalException("E60099", "an imported playlist failed to be made", cause = e))
                    snackbar(errorText("E60099").load())
                } finally {
                    busy = false
                }
            }
        }
    }
}

/** The import under way: how far the search is, then each playlist, open to check and make. */
@Composable
internal fun PlaylistImportPage(graph: AppGraph, onOpen: (index: Int) -> Unit, onPlaylist: (Long) -> Unit, onBack: () -> Unit) {
    val import = graph.playlistImport
    val scope = rememberCoroutineScope()
    val lists = import.lists
    LaunchedEffect(lists.isEmpty()) { if (lists.isEmpty()) onBack() }
    val create = rememberImportCreator(graph)
    val retry by remember(graph) { graph.settings.flow(AppSettings.retryMissingSongs) }.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    TrackScroll { listState.canScrollBackward }
    Column(Modifier.fillMaxSize()) {
        DrillDownHeader(
            stringResource(Res.string.import_title),
            onBack = onBack,
            trailing = {
                MoreMenu(ItemActions(listOf(MenuEntry(stringResource(Res.string.import_cancel), MenuIcons.Delete) { import.discard() })))
            },
        )
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current + 16.dp)) {
            item { SearchCard(graph, import) }
            itemsIndexed(lists) { index, list -> ImportListRow(import, list) { list.createdId?.let(onPlaylist) ?: onOpen(index) } }
            item {
                val waiting = lists.filter { it.createdId == null }
                if (!import.searching && waiting.size > 1) {
                    Button(onClick = { create(waiting) {} }, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text(stringResource(Res.string.import_create_all)) }
                }
                SheetSectionLabel(stringResource(Res.string.import_afterwards))
                SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    ToggleTile(
                        stringResource(Res.string.import_retry),
                        checked = retry,
                        onCheckedChange = { on -> scope.launch { graph.settings.put(AppSettings.retryMissingSongs, on) } },
                        supporting = stringResource(Res.string.import_retry_hint),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchCard(graph: AppGraph, import: PlaylistImport) {
    val wanted = remember(import.lists) { import.lists.flatMap { it.songs }.toSet().size }
    val done = import.answers.size
    SegmentedList(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(if (import.searching) Res.string.import_searching else Res.string.import_searched),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            LinearProgressIndicator(progress = { if (wanted == 0) 0f else done.toFloat() / wanted }, modifier = Modifier.fillMaxWidth().height(8.dp))
            Text(
                stringResource(if (import.searching) Res.string.import_progress else Res.string.import_searched_of, done, wanted),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ImportFailures(graph, import)
        }
    }
}

/** The places that did not answer, each with why, and the way to ask them again. */
@Composable
internal fun ImportFailures(graph: AppGraph, import: PlaylistImport) {
    if (import.failures.isEmpty() || import.searching) return
    import.failures.forEach { (place, error) ->
        Text(
            failureLine(graph, place, error),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
    Row {
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { import.retry() }) { Text(stringResource(Res.string.retry)) }
    }
}

@Composable
private fun ImportListRow(import: PlaylistImport, list: ImportList, onClick: () -> Unit) {
    val tally = rememberTally(import, list)
    val made = list.createdId != null
    val counts = if (tally.done || !import.searching) {
        listOfNotNull(
            stringResource(Res.string.import_found_of, tally.found, tally.total),
            tally.doubtful.takeIf { it > 0 }?.let { stringResource(Res.string.import_to_check, it) },
        ).joinToString(" · ")
    } else {
        stringResource(Res.string.import_searched_of, tally.searched, tally.total)
    }
    ListTile(
        list.name,
        supporting = counts,
        icon = Symbols.AutoMirrored.Outlined.QueueMusic,
        trailing = {
            when {
                made -> Icon(Symbols.Rounded.CheckCircle, stringResource(Res.string.import_open_playlist), tint = MaterialTheme.colorScheme.primary)
                import.searching && !tally.done -> PageLoadingIndicator(Modifier.padding(4.dp))
                else -> ListTileChevron()
            }
        },
        onClick = onClick.takeIf { made || tally.done || !import.searching },
    )
}
