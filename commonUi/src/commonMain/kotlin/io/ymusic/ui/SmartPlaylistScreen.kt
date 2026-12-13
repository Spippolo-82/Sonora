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
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_delete_playlist
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.playlist_no_songs
import io.ymusic.ui.resources.smart_edit
import io.ymusic.ui.server.ServerSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental

/** A smart playlist over the device and music servers: its songs as its rules pick them now. */
@Composable
internal fun SmartPlaylistScreen(graph: AppGraph, coordinator: PlaybackCoordinator, id: Long, onBack: () -> Unit) {
    val log = remember { graph.logger?.fork("smart-playlist", mapOf("id" to id.toString())) }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val playlists by remember(graph) { SmartPlaylistStore.flow(graph.settings) }.collectAsState(SmartPlaylistStore.all(graph.settings))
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
            songs = smartPlaylistMixed(graph, playlist, log)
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
        var library by remember { mutableStateOf<List<MediaStoreItem>>(emptyList()) }
        var stats by remember { mutableStateOf(SmartStats.None) }
        LaunchedEffect(graph) {
            library = graph.mediaStore?.allItems().orEmpty()
            stats = SmartStats.load(graph)
        }
        val accounts by remember(graph) { ServerSettings.accountsFlow(graph.settings) }.collectAsState(emptyList())
        val device = if (graph.mediaStore != null) listOf(SmartSourceOption(SmartPlaylist.DEVICE, stringResource(AppSource.Local.label), AppSource.Local.icon)) else emptyList()
        SmartPlaylistEditor(
            initial = playlist,
            library = library,
            stats = stats,
            sources = device + accounts.map { SmartSourceOption(it.id, sourceTitle(AppSource.Server, it, accounts), it.kind.icon) } +
                SmartSourceOption(SmartPlaylist.YOUTUBE, stringResource(AppSource.YouTube.label), AppSource.YouTube.icon),
            loadSource = { key -> smartEditorSourceSongs(graph, key, log) { snackbar(it) } },
            onDismiss = { editing = false },
            onSave = { saved ->
                editing = false
                scope.launch { SmartPlaylistStore.save(graph.settings, saved) }
            },
        )
    }
    if (deleting && playlist != null) {
        DeletePlaylistDialog(playlist.name, onDismiss = { deleting = false }, delete = { SmartPlaylistStore.delete(graph.settings, id) })
    }

    val loaded = songs
    val listState = rememberLazyListState()
    TrackScroll { listState.canScrollBackward }
    Column(Modifier.fillMaxSize()) {
        DrillDownHeader(
            "",
            onBack = onBack,
            trailing = {
                if (playlist != null) {
                    MoreMenu(
                        ItemActions(
                            listOf(
                                stringResource(Res.string.smart_edit) to { editing = true },
                                stringResource(Res.string.menu_delete_playlist) to { deleting = true },
                            ),
                        ),
                    )
                }
            },
        )
        val code = errorCode
        when {
            code != null -> ErrorState(code) { reloads++ }
            loaded == null -> CenteredBox { PageLoadingIndicator() }
            loaded.items.isEmpty() -> EmptyState(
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
                        meta = pluralStringResource(Res.plurals.n_songs, loaded.items.size, loaded.items.size),
                        onPlay = { play(loaded, 0) },
                        onShuffle = { play(loaded, loaded.items.indices.random(), shuffle = true) },
                    )
                }
                itemsIndexed(loaded.items) { index, item ->
                    MixedSongRow(item, server = serverIconOf(graph, loaded.serverRefs.getOrNull(index)), onPlay = { play(loaded, index) }, onRemove = null)
                }
            }
        }
    }
}
