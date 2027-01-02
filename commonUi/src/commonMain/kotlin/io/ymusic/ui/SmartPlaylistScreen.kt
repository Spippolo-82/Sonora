package io.ymusic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MenuEntry
import io.sonora.ui.library.DeletePlaylistDialog
import io.sonora.ui.library.DrillDownHeader
import io.sonora.ui.library.NothingMarked
import io.sonora.ui.playlists.rememberMixedSongTools
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_delete_playlist
import io.ymusic.ui.resources.playlist_no_songs
import io.ymusic.ui.resources.smart_edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental

/** A smart playlist over the device and music servers: its songs as its rules pick them now. */
@Composable
internal fun SmartPlaylistScreen(graph: AppGraph, coordinator: PlaybackCoordinator, id: Long, onBack: () -> Unit) {
    val log = remember { graph.logger?.fork("smart-playlist", mapOf("id" to id.toString())) }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val playlists by remember(graph) { graph.smartPlaylists.playlists }.collectAsState(graph.smartPlaylists.all())
    val playlist = playlists.firstOrNull { it.id == id }
    var songs by remember { mutableStateOf<MixedPlaylistSongs?>(null) }
    var errorCode by remember { mutableStateOf<String?>(null) }
    var reloads by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    LaunchedEffect(playlist, reloads) {
        if (playlist == null) {
            onBack()
            return@LaunchedEffect
        }
        errorCode = null
        try {
            songs = smartPlaylistMixed(graph, playlist)
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            log?.captureUnlessEnvironmental(TechnicalException("E60081", "smart playlist failed to load its songs", cause = e))
            errorCode = "E60081"
        }
    }

    fun play(list: MixedPlaylistSongs, index: Int, shuffle: Boolean? = null) {
        scope.launch {
            try {
                coordinator.playMixed(list, index, shuffle)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                log?.captureError(TechnicalException("E60082", "smart playlist failed to start playing", cause = e))
                snackbar(errorText("E60082").load())
            }
        }
    }

    if (editing && playlist != null) {
        SmartPlaylistSheet(graph, initial = playlist, onDismiss = { editing = false })
    }
    if (deleting && playlist != null) {
        DeletePlaylistDialog(playlist.name, onDismiss = { deleting = false }, delete = { graph.smartPlaylists.delete(id) })
    }

    val loaded = songs
    val listState = rememberLazyListState()
    TrackScroll { listState.canScrollBackward }
    Column(Modifier.fillMaxSize()) {
        val own = if (playlist == null) {
            emptyList()
        } else {
            listOf(
                MenuEntry(stringResource(Res.string.smart_edit), MenuIcons.Edit) { editing = true },
                MenuEntry(stringResource(Res.string.menu_delete_playlist), MenuIcons.Delete) { deleting = true },
            )
        }
        val tools = loaded?.takeIf { it.items.isNotEmpty() }?.let { rememberMixedSongTools(graph, coordinator, id, it, listState, above = 2) }
        if (tools == null) {
            DrillDownHeader(playlist?.name.orEmpty(), onBack = onBack, trailing = { if (own.isNotEmpty()) MoreMenu(ItemActions(own)) })
        } else {
            tools.Header(onBack, own)
        }
        val code = errorCode
        when {
            code != null -> ErrorState(code) { reloads++ }
            loaded == null -> CenteredBox { PageLoadingIndicator() }
            tools == null -> EmptyState(
                stringResource(Res.string.playlist_no_songs),
                Modifier.fillMaxWidth().height(320.dp),
                icon = Symbols.Default.AutoAwesome,
                onReload = { reloads++ },
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().itemList(),
                state = listState,
                contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current),
            ) {
                item {
                    DetailHero(
                        title = playlist?.name ?: loaded.name,
                        cover = { shape -> ArtImage(loaded.items.firstNotNullOfOrNull { it.displayThumbnailUrl }, shape) { ThumbPlaceholder(Symbols.Default.AutoAwesome, 64.dp) } },
                        art = loaded.items.firstNotNullOfOrNull { it.displayThumbnailUrl },
                        facts = albumFacts(null, loaded.items.size, loaded.items.sumOf { it.durationMs ?: 0L }.takeIf { it > 0 }),
                        onPlay = { play(tools.listed, 0) }.takeIf { tools.shown.isNotEmpty() },
                        onShuffle = { play(tools.listed, tools.shown.indices.random(), shuffle = true) }.takeIf { tools.shown.isNotEmpty() },
                    )
                }
                item { tools.FilterRow() }
                if (tools.shown.isEmpty()) item { NothingMarked() }
                itemsIndexed(tools.shown) { index, place ->
                    val ref = loaded.serverRefs.getOrNull(place)
                    MixedSongRow(loaded.items[place], ref, tools.marks.getOrNull(place), serverIconOf(graph, ref), pick = tools.pick(place), onPlay = { play(tools.listed, index) }, onRemove = null)
                }
            }
        }
    }
}
