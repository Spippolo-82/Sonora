package io.ymusic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.MediaRowPadding
import io.sonora.core.design.MenuEntry
import io.sonora.core.model.MediaUri
import io.sonora.core.playback.SourceTracks
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.library.DeletePlaylistDialog
import io.sonora.ui.library.DrillDownHeader
import io.sonora.ui.library.NothingMarked
import io.sonora.ui.library.PlaylistNameDialog
import io.sonora.ui.library.RowPick
import io.sonora.ui.library.SongRowEnd
import io.sonora.ui.library.songPress
import io.sonora.ui.nowplaying.rememberPlayableActions
import io.sonora.ui.playlists.imports.LookForMissingOnOpen
import io.sonora.ui.playlists.imports.MissingSongRow
import io.sonora.ui.playlists.imports.MissingSongSheet
import io.sonora.ui.playlists.imports.MissingSongsBanner
import io.sonora.ui.playlists.rememberMixedSongTools
import io.sonora.ui.sources.pages.rememberPlayingTrack
import io.sonora.ui.sources.sourceIcon
import io.sonora.ui.widgets.PlayingBandPadding
import io.ymusic.player.PlayableItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.playhistory.MixedRow
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_delete_playlist
import io.ymusic.ui.resources.menu_remove_from_playlist
import io.ymusic.ui.resources.menu_rename
import io.ymusic.ui.resources.mixed_empty_hint
import io.ymusic.ui.resources.playlist_no_songs
import io.ymusic.ui.resources.playlist_rename_confirm
import io.ymusic.ui.resources.playlist_rename_title
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental

/** A mixed playlist's songs, of any source: tap one to play the playlist from it. */
@Composable
internal fun MixedPlaylistScreen(graph: AppGraph, coordinator: PlaybackCoordinator, id: Long, onBack: () -> Unit) {
    val store = graph.mixedPlaylists ?: run {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val log = remember { graph.logger?.fork("mixed-playlist", mapOf("id" to id.toString())) }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var songs by remember { mutableStateOf<MixedPlaylistSongs?>(null) }
    var errorCode by remember { mutableStateOf<String?>(null) }
    var reloads by remember { mutableStateOf(0) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<IndexedValue<MixedRow.Missing>?>(null) }

    LaunchedEffect(store, id, reloads) {
        store.changes.onStart { emit(Unit) }.collect {
            try {
                val loaded = store.load(id)
                if (loaded == null) {
                    onBack()
                    return@collect
                }
                songs = loaded
                errorCode = null
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                log?.captureUnlessEnvironmental(TechnicalException("E60075", "mixed playlist failed to load", cause = e))
                errorCode = "E60075"
            }
        }
    }

    fun run(code: String, what: String, action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                log?.captureError(TechnicalException(code, what, cause = e))
                snackbar(errorText(code).load())
            }
        }
    }

    fun play(list: MixedPlaylistSongs, index: Int, shuffle: Boolean? = null) =
        run("E60076", "mixed playlist failed to start playing") { coordinator.playMixed(list, index, shuffle) }

    val loaded = songs
    if (renaming && loaded != null) {
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_rename_title),
            confirmLabel = stringResource(Res.string.playlist_rename_confirm),
            initial = loaded.name,
            existingNames = emptyList(),
            onDismiss = { renaming = false },
            onConfirm = { name -> store.rename(id, name) },
        )
    }
    if (deleting && loaded != null) {
        DeletePlaylistDialog(loaded.name, onDismiss = { deleting = false }, delete = { store.delete(id) })
    }

    opened?.let { (position, row) -> MissingSongSheet(graph, store, id, position, row, ::run) { opened = null } }
    LookForMissingOnOpen(graph, id, loaded)

    val listState = rememberLazyListState()
    TrackScroll { listState.canScrollBackward }
    Column(Modifier.fillMaxSize()) {
        val own = if (loaded == null) {
            emptyList()
        } else {
            listOf(
                MenuEntry(stringResource(Res.string.menu_rename), MenuIcons.Rename) { renaming = true },
                MenuEntry(stringResource(Res.string.menu_delete_playlist), MenuIcons.Delete) { deleting = true },
            )
        }
        val tools = loaded?.takeIf { it.rows.isNotEmpty() }?.let { rememberMixedSongTools(graph, coordinator, id, it, listState, above = if (it.missing.isEmpty()) 2 else 3) }
        if (tools == null) {
            DrillDownHeader(loaded?.name.orEmpty(), onBack = onBack, trailing = { if (own.isNotEmpty()) MoreMenu(ItemActions(own)) })
        } else {
            tools.Header(onBack, own)
        }
        val code = errorCode
        when {
            code != null -> ErrorState(code) { reloads++ }
            loaded == null -> CenteredBox { PageLoadingIndicator() }
            tools == null -> EmptyState(
                stringResource(Res.string.mixed_empty_hint),
                Modifier.fillMaxWidth().height(320.dp),
                title = stringResource(Res.string.playlist_no_songs),
                icon = Symbols.AutoMirrored.Outlined.QueueMusic,
                onReload = null,
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().itemList(),
                state = listState,
                contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current),
            ) {
                val missing = loaded.missing
                item {
                    DetailHero(
                        title = loaded.name,
                        cover = { shape -> ArtImage(loaded.items.firstNotNullOfOrNull { it.displayThumbnailUrl }, shape) { ThumbPlaceholder(Symbols.AutoMirrored.Outlined.QueueMusic, 64.dp) } },
                        art = loaded.items.firstNotNullOfOrNull { it.displayThumbnailUrl },
                        facts = albumFacts(null, loaded.rows.size, (loaded.items.sumOf { it.durationMs ?: 0L } + missing.sumOf { it.durationMs ?: 0L }).takeIf { it > 0 }),
                        onPlay = { play(tools.listed, 0) }.takeIf { tools.shown.isNotEmpty() },
                        onShuffle = { play(tools.listed, tools.shown.indices.random(), shuffle = true) }.takeIf { tools.shown.isNotEmpty() },
                    )
                }
                if (missing.isNotEmpty()) item { MissingSongsBanner(graph, id, missing, ::run) }
                item { tools.FilterRow() }
                if (tools.filter.on && tools.shown.isEmpty()) item { NothingMarked() }
                val places = tools.shown.withIndex().associate { (index, place) -> place to index }
                // The rows keep their place in the whole playlist, which is what removing one goes by; a filter hides the missing songs.
                items(loaded.rows.withIndex().filter { (_, row) -> if (row is MixedRow.Song) row.index in places else !tools.filter.on }) { (position, row) ->
                    val remove = { run("E60078", "mixed playlist failed to drop a song") { store.remove(id, position, row) } }
                    when (row) {
                        is MixedRow.Missing -> MissingSongRow(row.song, onClick = { opened = IndexedValue(position, row) }, onRemove = remove)
                        is MixedRow.Song -> {
                            val ref = loaded.serverRefs.getOrNull(row.index)
                            MixedSongRow(
                                loaded.items[row.index],
                                ref,
                                mark = tools.marks.getOrNull(row.index),
                                server = serverIconOf(graph, ref),
                                pick = tools.pick(row.index),
                                onPlay = { play(tools.listed, places.getValue(row.index)) },
                                onRemove = remove,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MixedSongRow(item: PlayableItem, ref: String?, mark: MediaUri?, server: ImageVector?, pick: RowPick?, onPlay: () -> Unit, onRemove: (() -> Unit)?) {
    val removeLabel = stringResource(Res.string.menu_remove_from_playlist)
    val playback = LocalPlayback.current
    val own = playback?.let { rememberPlayableActions(it, item) { it.graph.serverRefs.refreshed(listOf(item), listOf(ref)).single() } }
    val actions = ItemActions(
        own?.entries.orEmpty() + listOfNotNull(onRemove?.let { MenuEntry(removeLabel, MenuIcons.RemoveFromPlaylist, it) }),
        title = item.displayTitle,
        subtitle = item.displaySubtitle,
        swipe = own?.swipe.orEmpty(),
        kinds = own?.kinds.orEmpty(),
        mark = mark,
        art = { item.displayThumbnailUrl },
    )
    val marks = rememberCoverMark(mark)
    val playing = playback != null && mark != null && rememberPlayingTrack(playback.graph).value == mark
    SwipeActionsRow(actions.takeUnless { pick?.selecting == true }) {
        MediaRow(
            title = item.displayTitle,
            modifier = Modifier.songPress(pick, playing, actions, onPlay),
            subtitle = item.displaySubtitle,
            lead = MediaRowLead.Art(marks = { RowBadgeMarks(marks) }) { shape -> ArtImage(item.displayThumbnailUrl, shape) { ThumbPlaceholder(Symbols.Default.MusicNote, 22.dp) } },
            sourceIcon = sourceIcon(item, server),
            playing = playing,
            duration = item.displayDuration,
            contentPadding = if (playing) PlayingBandPadding else MediaRowPadding,
        ) { SongRowEnd(pick, actions) }
    }
}

internal fun sourceIcon(item: PlayableItem, server: ImageVector?): ImageVector = when {
    item is PlayableItem.YtMedia -> AppSource.YouTube.icon
    server != null -> server
    item is PlayableItem.LocalMedia && item.uri.startsWith("http") -> AppSource.Podcasts.icon
    else -> AppSource.Local.icon
}

/** The icon of the server or other source [ref] ([SourceTracks.refOf]) streams from; null for a song of neither. */
internal fun serverIconOf(graph: AppGraph, ref: String?): ImageVector? = ref?.let {
    val source = SourceTracks.uriOfRef(it)?.sourceType?.takeIf { type -> type != ServerSource.SOURCE_TYPE }
    if (source != null) graph.core.uiExtensions.sourceIcon(source) else graph.serverRefs.server(it.substringBefore('/'))?.account?.kind?.icon ?: AppSource.Server.icon
}
