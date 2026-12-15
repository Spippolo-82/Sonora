package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MenuEntry
import io.sonora.ui.library.DeletePlaylistDialog
import io.sonora.ui.library.DrillDownHeader
import io.sonora.ui.library.LibraryThumb
import io.sonora.ui.library.PlaylistNameDialog
import io.ymusic.player.PlayableItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.playhistory.MixedSongPlaylists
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

    val listState = rememberLazyListState()
    TrackScroll { listState.canScrollBackward }
    Column(Modifier.fillMaxSize()) {
        DrillDownHeader(
            if (loaded?.items.isNullOrEmpty()) loaded?.name.orEmpty() else "",
            onBack = onBack,
            trailing = {
                if (loaded != null) {
                    MoreMenu(
                        ItemActions(
                            listOf(
                                MenuEntry(stringResource(Res.string.menu_rename), MenuIcons.Rename) { renaming = true },
                                MenuEntry(stringResource(Res.string.menu_delete_playlist), MenuIcons.Delete) { deleting = true },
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
                item {
                    DetailHero(
                        title = loaded.name,
                        cover = { shape -> ArtImage(loaded.items.firstNotNullOfOrNull { it.displayThumbnailUrl }, shape) { ThumbPlaceholder(Symbols.AutoMirrored.Outlined.QueueMusic, 64.dp) } },
                        art = loaded.items.firstNotNullOfOrNull { it.displayThumbnailUrl },
                        facts = albumFacts(null, loaded.items.size, loaded.items.sumOf { it.durationMs ?: 0L }.takeIf { it > 0 }),
                        onPlay = { play(loaded, 0) },
                        onShuffle = { play(loaded, loaded.items.indices.random(), shuffle = true) },
                    )
                }
                itemsIndexed(loaded.items) { index, item ->
                    MixedSongRow(
                        item,
                        server = serverIconOf(graph, loaded.serverRefs.getOrNull(index)),
                        onPlay = { play(loaded, index) },
                        onRemove = {
                            run("E60078", "mixed playlist failed to drop a song") {
                                removeAt(store, id, loaded, index)
                            }
                        },
                    )
                }
            }
        }
    }
}

private suspend fun removeAt(store: MixedSongPlaylists, id: Long, songs: MixedPlaylistSongs, index: Int) {
    val refs = songs.serverRefs.takeIf { it.size == songs.items.size } ?: List(songs.items.size) { null }
    store.setSongs(id, songs.items.filterIndexed { i, _ -> i != index }, refs.filterIndexed { i, _ -> i != index })
}

@Composable
internal fun MixedSongRow(item: PlayableItem, server: ImageVector?, onPlay: () -> Unit, onRemove: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onPlay)
            .padding(start = DesignSpacing.Space16, end = DesignSpacing.Space4, top = DesignSpacing.Space8, bottom = DesignSpacing.Space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
    ) {
        LibraryThumb(Symbols.Default.MusicNote, badge = null, artUrl = item.displayThumbnailUrl)
        Column(Modifier.weight(1f)) {
            Text(item.displayTitle, style = ListTitleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space4)) {
                Icon(sourceIcon(item, server), null, Modifier.size(14.dp), tint = DesignColors.InkSecondary)
                Text(
                    listOfNotNull(item.displaySubtitle, item.displayDuration).joinToString(" · "),
                    style = ListSubStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onRemove != null) MoreMenu(ItemActions(listOf(MenuEntry(stringResource(Res.string.menu_remove_from_playlist), MenuIcons.RemoveFromPlaylist, onRemove))))
    }
}

private fun sourceIcon(item: PlayableItem, server: ImageVector?): ImageVector = when {
    item is PlayableItem.YtMedia -> AppSource.YouTube.icon
    server != null -> server
    item is PlayableItem.LocalMedia && item.uri.startsWith("http") -> AppSource.Podcasts.icon
    else -> AppSource.Local.icon
}

/** The logo of the server [ref] (`<server id>/<song id>`) streams from; null for a song of no server. */
internal fun serverIconOf(graph: AppGraph, ref: String?): ImageVector? =
    ref?.let { graph.serverRefs.server(it.substringBefore('/'))?.account?.kind?.icon ?: AppSource.Server.icon }
