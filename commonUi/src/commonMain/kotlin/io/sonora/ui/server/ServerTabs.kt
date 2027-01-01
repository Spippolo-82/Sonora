package io.sonora.ui.server

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.library.MarkFilter
import io.sonora.ui.library.entityMenu
import io.ymusic.ui.LocalPlayback
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.smart_server_new
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ArtistsTab(
    server: MusicServer,
    albumArtists: Boolean = false,
    starred: Boolean = false,
    narrow: MarkFilter = MarkFilter(),
    byStars: Boolean = false,
    onOpen: (ServerArtist) -> Unit,
) {
    val log = LocalPlayback.current?.graph?.logger
    val load: suspend () -> ListedArtists = {
        val favorites = if (starred) server.starredArtists() else favoriteArtists(server, log)
        val ids = favorites?.mapTo(HashSet()) { it.id }
        val artists = when {
            starred && albumArtists -> server.albumArtists().filter { it.id in ids.orEmpty() }
            starred -> favorites.orEmpty()
            albumArtists -> server.albumArtists()
            else -> server.artists()
        }
        ListedArtists(artists, ids)
    }
    Loaded(key = Triple(server, albumArtists, starred), load = load) { all ->
        val marks = rememberListedMarks()
        val artists = remember(all, narrow, marks, byStars) {
            narrow.arranged(all.artists, marks, byStars) { it.of(ServerSource.uri(server.account, MediaEntityType.Artist, id), all.liked(this), rating) }
        }
        if (artists.isEmpty()) {
            Empty()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(artists, key = { it.id }) { artist -> ArtistRow(server, artist, all.liked(artist)) { onOpen(artist) } }
            }
        }
    }
}

/** A server's artists and the ids of its favorite ones, null where it does not tell. */
private class ListedArtists(val artists: List<ServerArtist>, private val favorites: Set<String>?) {
    fun liked(artist: ServerArtist): Boolean? = favorites?.let { artist.id in it }
}

private suspend fun favoriteArtists(server: MusicServer, log: Logger?): List<ServerArtist>? = if (!server.starsArtists) {
    null
} else {
    try {
        server.starredArtists()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.fork("server-artists")?.log(Logger.Level.WARN, "the favorite artists failed to load; they show the hearts kept on the device", e)
        null
    }
}

@Composable
internal fun PlaylistsTab(
    server: MusicServer,
    version: Int,
    onNew: (() -> Unit)?,
    onNewSmart: (() -> Unit)?,
    onOpen: (ServerPlaylist) -> Unit,
) {
    Loaded(key = server to version, load = { server.playlists() }) { playlists ->
        if (playlists.isEmpty() && onNew == null) {
            Empty()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                if (onNew != null) {
                    item {
                        ListRow(
                            title = stringResource(Res.string.playlist_create_title),
                            subtitle = "",
                            art = { ThumbPlaceholder(Symbols.Default.Add, 24.dp) },
                            onClick = onNew,
                        )
                    }
                }
                if (onNewSmart != null) {
                    item {
                        ListRow(
                            title = stringResource(Res.string.smart_server_new),
                            subtitle = "",
                            art = { ThumbPlaceholder(Symbols.Default.AutoAwesome, 24.dp) },
                            onClick = onNewSmart,
                        )
                    }
                }
                items(playlists, key = { it.id }) { playlist ->
                    ListRow(
                        title = playlist.name,
                        subtitle = pluralStringResource(Res.plurals.n_songs, playlist.songCount, playlist.songCount),
                        art = { ThumbPlaceholder(if (playlist.smart) Symbols.Default.AutoAwesome else Symbols.AutoMirrored.Outlined.QueueMusic, 24.dp) },
                        onClick = { onOpen(playlist) },
                        menu = entityMenu(playlist.canonical(server.account)),
                    )
                }
            }
        }
    }
}
