package io.sonora.ui.sources.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MenuEntry
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.spi.PlaylistReadCapability
import io.sonora.core.spi.PlaylistWriteCapability
import io.sonora.core.spi.SourceRegistry
import io.sonora.ui.library.LibraryPlaylistEditDialogs
import io.sonora.ui.library.LibraryPlaylistEdits
import io.sonora.ui.library.PlaylistEdit
import io.sonora.ui.sources.menuKeyOf
import io.sonora.ui.sources.sourceIcon
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DetailHero
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.albumFacts
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playlistsChanged
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_delete_playlist
import io.ymusic.ui.resources.menu_rename
import org.jetbrains.compose.resources.stringResource

/** The rename and delete [playlist]'s source allows, null where it allows neither. */
internal fun playlistEdit(sources: SourceRegistry, playlist: CanonicalPlaylist, name: String = playlist.name): PlaylistEdit? {
    val write = sources.offer<PlaylistWriteCapability>(playlist.uri) ?: return null
    val rename: suspend (String) -> Unit = { write.renamePlaylist(playlist.uri, it) }
    val delete: suspend () -> Unit = { write.deletePlaylist(playlist.uri) }
    val allowed = playlist.capabilities
    return PlaylistEdit(name, rename.takeIf { allowed.canRename }, delete.takeIf { allowed.canDelete }).takeIf { allowed.canRename || allowed.canDelete }
}

@Composable
internal fun SourcePlaylistPage(page: SourcePage, playlist: CanonicalPlaylist) {
    val graph = page.graph
    val state = page.load("songs") { page.offer<PlaylistReadCapability>().playlistTracks(playlist.uri) }
    val tracks = state.result?.getOrNull()
    val actions = rememberSourceActions(graph, page.coordinator)
    val menu = rememberSourceSongMenu(actions, page.open)
    val playing by rememberPlayingTrack(graph)
    val kept by rememberKeptTracks(graph)
    val downloads = downloadChips(actions, tracks)
    val icon = graph.core.uiExtensions.sourceIcon(playlist.uri.sourceType)
    var name by remember(playlist) { mutableStateOf(playlist.name) }
    val cover = playlist.artworkUrl ?: tracks?.firstNotNullOfOrNull { it.artworkUrl }

    val edits = remember { LibraryPlaylistEdits() }
    val changed = { menuKeyOf(playlist.uri, emptyList())?.let(graph::playlistsChanged) }
    LibraryPlaylistEditDialogs(graph, edits) { changed() }
    val edit = playlistEdit(graph.core.sources, playlist, name)?.let { allowed ->
        PlaylistEdit(
            allowed.name,
            allowed.rename?.let { rename ->
                {
                    rename(it)
                    name = it
                }
            },
            allowed.delete?.let { delete ->
                {
                    delete()
                    changed()
                    page.onBack()
                }
            },
        )
    }
    val entries = songsEntries(actions, tracks) + shareEntries(actions, playlist) + listOfNotNull(
        edit?.rename?.let { MenuEntry(stringResource(Res.string.menu_rename), MenuIcons.Rename) { edits.renaming = edit } },
        edit?.delete?.let { MenuEntry(stringResource(Res.string.menu_delete_playlist), MenuIcons.Delete) { edits.deleting = edit } },
    )
    SourcePageFrame(page.onBack, entries) { wide, _ ->
        item {
            DetailHero(
                title = name,
                cover = { shape -> ArtImage(cover, shape) { ThumbPlaceholder(Symbols.AutoMirrored.Outlined.QueueMusic, 64.dp) } },
                subtitle = page.sourceName,
                facts = tracks?.let { albumFacts(null, it.size, it.totalMs()) }.orEmpty(),
                art = cover,
                onPlay = tracks?.takeIf { it.isNotEmpty() }?.let { { actions.play(it, 0, shuffle = false, from = name) } },
                onShuffle = tracks?.takeIf { it.isNotEmpty() }?.let { { actions.play(it, it.indices.random(), shuffle = true, from = name) } },
                chips = downloads,
            )
        }
        loadedRows(state) { songs ->
            val style = SongListStyle(numbered = false, sourceIcon = icon, wide = wide, playing = playing, kept = kept)
            sourceSongs(songs, style, menu, subtitle = { it.artistAndAlbum() }) { actions.play(songs, it, from = name) }
        }
    }
}
