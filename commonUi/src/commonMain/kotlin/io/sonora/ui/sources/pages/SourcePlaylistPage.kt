package io.sonora.ui.sources.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.spi.PlaylistEditCapability
import io.sonora.core.spi.PlaylistPagesCapability
import io.sonora.core.spi.SourceRegistry
import io.sonora.ui.library.PlaylistEdit
import io.sonora.ui.sources.serverAccountOf
import io.sonora.ui.sources.sourceIcon
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DetailHero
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
            sourceSongs(songs, style, { index, track -> edits.songMenu(menu(track), index, track) }, subtitle = { it.artistAndAlbum() }) { actions.play(songs, it, from = name) }
        }
    }
}
