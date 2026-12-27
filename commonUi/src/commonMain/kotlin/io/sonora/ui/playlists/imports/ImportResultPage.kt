package io.sonora.ui.playlists.imports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.spi.playlists.WantedSong
import io.sonora.ui.library.DrillDownHeader
import io.sonora.ui.library.formatDuration
import io.sonora.ui.widgets.PageNotice
import io.sonora.ui.widgets.PageNoticeAction
import io.ymusic.ui.AppChip
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.ArtImage
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.import_all
import io.ymusic.ui.resources.import_change
import io.ymusic.ui.resources.import_check_chip
import io.ymusic.ui.resources.import_create
import io.ymusic.ui.resources.import_create_anyway
import io.ymusic.ui.resources.import_find
import io.ymusic.ui.resources.import_found_count
import io.ymusic.ui.resources.import_length_differs
import io.ymusic.ui.resources.import_missing_chip
import io.ymusic.ui.resources.import_missing_count
import io.ymusic.ui.resources.import_none_anywhere
import io.ymusic.ui.resources.import_none_no_youtube
import io.ymusic.ui.resources.import_none_title
import io.ymusic.ui.resources.import_not_in_sources
import io.ymusic.ui.resources.import_on_youtube
import io.ymusic.ui.resources.import_other_file
import io.ymusic.ui.resources.import_songs_from
import io.ymusic.ui.resources.import_to_check
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.retry
import io.ymusic.ui.serverIconOf
import io.ymusic.ui.sourceIcon
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private enum class ResultFilter { All, ToCheck, Missing }

/** What the search found for one imported playlist: the doubtful songs to change, the missing ones to find by hand, then the playlist is made. */
@Composable
internal fun ImportResultPage(graph: AppGraph, index: Int, onCreated: (Long) -> Unit, onBack: () -> Unit) {
    val import = graph.playlistImport
    val list = import.lists.getOrNull(index) ?: run {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val tally = rememberTally(import, list)
    val create = rememberImportCreator(graph)
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var filter by remember { mutableStateOf(ResultFilter.All) }
    var changing by remember { mutableStateOf<WantedSong?>(null) }
    changing?.let { song ->
        FindByHandSheet(graph, song, onDismiss = { changing = null }) { found ->
            import.answer(song, found)
            changing = null
        }
    }
    import.offered?.let { offered ->
        WhatToImportSheet(graph, offered, onDismiss = import::dismissOffered) { picked ->
            import.start(picked)
            onBack()
        }
    }
    Column(Modifier.fillMaxSize()) {
        DrillDownHeader(list.name, onBack = onBack)
        if (tally.done && tally.found == 0) {
            NothingFound(
                graph,
                import,
                onAnotherFile = {
                    scope.launch {
                        val problem = import.readFile(import.origin)
                        if (problem != null) snackbar(problem.load())
                    }
                },
                onCreateAnyway = { create(listOf(list), onCreated) },
            )
            return@Column
        }
        val shown = list.songs.filter { song ->
            when (filter) {
                ResultFilter.All -> true
                ResultFilter.ToCheck -> import.answers[song]?.sure == false
                ResultFilter.Missing -> import.answers[song] == null
            }
        }
        val listState = rememberLazyListState()
        TrackScroll { listState.canScrollBackward }
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(bottom = 8.dp)) {
            item { ResultCard(graph, import, list, tally) }
            item {
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppChip(stringResource(Res.string.import_all), filter == ResultFilter.All) { filter = ResultFilter.All }
                    if (tally.doubtful > 0) AppChip(stringResource(Res.string.import_check_chip, tally.doubtful), filter == ResultFilter.ToCheck) { filter = ResultFilter.ToCheck }
                    if (tally.missing > 0) AppChip(stringResource(Res.string.import_missing_chip, tally.missing), filter == ResultFilter.Missing) { filter = ResultFilter.Missing }
                }
            }
            items(shown) { song -> ResultRow(graph, song, import.answers[song]) { changing = song } }
        }
        Button(
            onClick = { create(listOf(list), onCreated) },
            enabled = tally.done,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LocalMiniPlayerInset.current + 16.dp),
        ) { Text(stringResource(Res.string.import_create)) }
    }
}

@Composable
private fun NothingFound(graph: AppGraph, import: PlaylistImport, onAnotherFile: () -> Unit, onCreateAnyway: () -> Unit) {
    val withoutYouTube = remember(import.answers.size) { searchPlaces(graph).any { it.key == AppSource.YouTubeMusic.key && !it.on } }
    val failed = import.failures.entries.map { (place, error) -> failureLine(graph, place, error) }
    PageNotice(
        Symbols.Outlined.Search,
        stringResource(Res.string.import_none_title),
        when {
            // A place that did not answer may have the songs.
            failed.isNotEmpty() -> failed.joinToString("\n")
            withoutYouTube -> stringResource(Res.string.import_none_no_youtube)
            else -> stringResource(Res.string.import_none_anywhere)
        },
        secondary = PageNoticeAction(stringResource(Res.string.retry)) { import.retry() },
        primary = if (withoutYouTube) {
            PageNoticeAction(stringResource(Res.string.import_on_youtube)) { import.retry(withYouTube = true) }
        } else {
            PageNoticeAction(stringResource(Res.string.import_other_file), onClick = onAnotherFile)
        },
        tertiary = PageNoticeAction(stringResource(Res.string.import_create_anyway), onClick = onCreateAnyway),
    )
}

@Composable
private fun ResultCard(graph: AppGraph, import: PlaylistImport, list: ImportList, tally: ImportTally) {
    val scheme = MaterialTheme.colorScheme
    SegmentedList(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val songs = pluralStringResource(Res.plurals.n_songs, list.songs.size, list.songs.size)
            Text(
                if (import.origin == ImportOrigin.File) songs else stringResource(Res.string.import_songs_from, songs, stringResource(import.origin.label)),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(tally.sure to scheme.primary, tally.doubtful to scheme.tertiary, tally.missing to scheme.error, tally.total - tally.searched to scheme.surfaceVariant)
                    .filter { it.first > 0 }
                    .forEach { (count, color) -> Box(Modifier.weight(count.toFloat()).height(8.dp).background(color, CircleShape)) }
            }
            Text(
                listOfNotNull(
                    pluralStringResource(Res.plurals.import_found_count, tally.sure, tally.sure),
                    tally.doubtful.takeIf { it > 0 }?.let { stringResource(Res.string.import_to_check, it) },
                    tally.missing.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.import_missing_count, it, it) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            ImportFailures(graph, import)
        }
    }
}

@Composable
private fun ResultRow(graph: AppGraph, song: WantedSong, found: FoundSong?, onChange: () -> Unit) {
    val item = found?.item
    MediaRow(
        title = item?.displayTitle ?: song.title,
        subtitle = if (item == null) stringResource(Res.string.import_not_in_sources) else listOfNotNull(item.displaySubtitle, lengthNote(song, found)).joinToString(" · "),
        lead = MediaRowLead.Art { shape ->
            ArtImage(item?.displayThumbnailUrl, shape) { ThumbPlaceholder(if (item == null) Symbols.Outlined.ErrorOutline else Symbols.Default.MusicNote, 22.dp) }
        },
        sourceIcon = item?.let { sourceIcon(it, serverIconOf(graph, found.serverRef)) },
    ) {
        if (found == null || !found.sure) FilledTonalButton(onClick = onChange) { Text(stringResource(if (found == null) Res.string.import_find else Res.string.import_change)) }
    }
}

/** Why a doubtful song may be another recording, when its length says so. */
@Composable
private fun lengthNote(song: WantedSong, found: FoundSong): String? {
    val have = formatDuration(found.item.durationMs) ?: return null
    val asked = formatDuration(song.durationMs) ?: return null
    return if (found.sure || have == asked) null else stringResource(Res.string.import_length_differs, have, asked)
}
