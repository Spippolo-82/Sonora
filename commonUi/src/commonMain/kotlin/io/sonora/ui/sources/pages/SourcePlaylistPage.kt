package io.sonora.ui.sources.pages

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.sonora.core.marks.MarkedItem
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.FavoriteCapability
import io.sonora.core.spi.PlaylistEditCapability
import io.sonora.core.spi.PlaylistPagesCapability
import io.sonora.core.spi.SourceRegistry
import io.sonora.ui.library.MarkFilter
import io.sonora.ui.library.NothingMarked
import io.sonora.ui.library.PlaylistEdit
import io.sonora.ui.library.RowPick
import io.sonora.ui.library.SongFilterRow
import io.sonora.ui.library.SongPickBar
import io.sonora.ui.library.SongPicks
import io.sonora.ui.library.rememberSongSelection
import io.sonora.ui.server.kept
import io.sonora.ui.server.rememberListedMarks
import io.sonora.ui.sources.serverAccountOf
import io.sonora.ui.sources.sourceIcon
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DetailHero
import io.ymusic.ui.MultiSelectionEffects
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.albumFacts
import io.ymusic.ui.icon
import io.ymusic.ui.icons.Symbols

/** The rename and delete [playlist]'s source allows, null where it allows neither. */
internal fun playlistEdit(sources: SourceRegistry, playlist: CanonicalPlaylist): PlaylistEdit? {
    val write = sources.offer<PlaylistEditCapability>(playlist.uri) ?: return null
    val rename: suspend (String) -> Unit = { write.renamePlaylist(playlist.uri, it) }
    val delete: suspend () -> Unit = { write.deletePlaylist(playlist.uri) }
    val allowed = playlist.capabilities
    return PlaylistEdit(playlist.name, rename.takeIf { allowed.canRename }, delete.takeIf { allowed.canDelete }).takeIf { allowed.canRename || allowed.canDelete }
}

@Composable
internal fun SourcePlaylistPage(page: SourcePage, playlist: CanonicalPlaylist) {
    val graph = page.graph
    val edits = rememberSourcePlaylistEdits(page, playlist)
    val state = page.loadTracks("songs ${page.playlists.version} ${edits.version}") { page.offer<PlaylistPagesCapability>().playlistTracks(playlist.uri) }
    val tracks = state.result?.getOrNull()
    val actions = edits.actions
    val menu = rememberSourceSongMenu(actions, page.open)
    val playing by rememberPlayingTrack(graph)
    val kept by rememberKeptTracks(graph)
    val downloads = downloadChips(actions, tracks)
    val icon = serverAccountOf(playlist.uri.instanceId, graph.servers.accounts())?.kind?.icon ?: graph.core.uiExtensions.sourceIcon(playlist.uri.sourceType)
    val name = playlist.name
    val cover = playlist.artworkUrl ?: tracks?.firstNotNullOfOrNull { it.artworkUrl }

    val entries = songsEntries(actions, tracks) + shareEntries(actions, playlist.copy(artworkUrl = cover)) + edits.entries()
    val marks = rememberListedMarks()
    var filter by remember(playlist.uri) { mutableStateOf(MarkFilter()) }
    // Each song with its place in the whole playlist, which is what the source removes one by.
    val shown = remember(tracks, marks, filter) { filter.kept(tracks.orEmpty().withIndex().toList(), marks) { it.of(value.uri, value.favorite, value.rating) } }
    val listed = shown.map { it.value }
    val keys = remember(shown) { shown.map { "${it.index}-${it.value.uri}" } }
    val selection = rememberSongSelection(playlist.uri, keys)
    val listState = rememberLazyListState()
    MultiSelectionEffects(selection, keys) { index ->
        if (listState.layoutInfo.visibleItemsInfo.none { it.key == keys[index] }) listState.scrollToItem(index + ROWS_ABOVE)
    }
    val bar: (@Composable () -> Unit)? = if (!selection.active) null else {
        {
            val picked = listed.filterIndexed { index, _ -> keys[index] in selection.selected }
            val picks = SongPicks(picked.map { MarkedItem(it.uri, it.favorite, it.rating) }, actions.download(picked)) { actions.items(picked) }
            SongPickBar(page.coordinator, selection, keys, picks)
        }
    }
    val hearts = tracks?.firstOrNull()?.let { graph.core.sources.offer<FavoriteCapability>(it.uri)?.favoriteTypes?.contains(MediaEntityType.Track) } == true
    SourcePageFrame(page.onBack, entries, listState, bar) { wide, _ ->
        item {
            DetailHero(
                title = name,
                cover = { shape -> ArtImage(cover, shape) { ThumbPlaceholder(Symbols.AutoMirrored.Outlined.QueueMusic, 64.dp) } },
                subtitle = page.sourceName,
                facts = tracks?.let { albumFacts(null, it.size, it.totalMs()) }.orEmpty(),
                art = cover,
                onPlay = listed.takeIf { it.isNotEmpty() }?.let { { actions.play(it, 0, shuffle = false, from = name) } },
                onShuffle = listed.takeIf { it.isNotEmpty() }?.let { { actions.play(it, it.indices.random(), shuffle = true, from = name) } },
                chips = downloads,
            )
        }
        loadedRows(state) {
            item { SongFilterRow(shown.size, filter, { filter = it }, hearts) }
            if (shown.isEmpty()) item { NothingMarked() }
            val style = SongListStyle(numbered = false, sourceIcon = icon, wide = wide, playing = playing, kept = kept) { RowPick(selection, keys[it]) }
            sourceSongs(listed, style, { index, track -> edits.songMenu(menu(track), shown[index].index, track) }, subtitle = { it.artistAndAlbum() }) { actions.play(listed, it, from = name) }
        }
    }
}

/** The rows over the songs of a playlist's page: its hero and its filters. */
private const val ROWS_ABOVE = 2
