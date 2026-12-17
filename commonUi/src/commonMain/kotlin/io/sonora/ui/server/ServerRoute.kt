package io.sonora.ui.server

import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.SongSort
import io.ymusic.ui.ServerReveal
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_sort_artist
import io.ymusic.ui.resources.nd_sort_most_played
import io.ymusic.ui.resources.nd_sort_name
import io.ymusic.ui.resources.nd_sort_random
import io.ymusic.ui.resources.nd_sort_recent
import io.ymusic.ui.resources.nd_sort_starred
import io.ymusic.ui.resources.nd_sort_year
import io.ymusic.ui.server.BrowseKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal sealed interface ServerRoute {
    /** Every album, in [sort] (the server's first order when null). */
    data class Albums(val sort: AlbumSort?) : ServerRoute
    data object Artists : ServerRoute
    data object AlbumArtists : ServerRoute
    data object Genres : ServerRoute

    /** A filtered list: Songs, Favorites, a genre, Recently played; [title] heads it. */
    data class Browse(
        val title: String,
        val kind: BrowseKind,
        val songSort: SongSort? = null,
        val albumSort: AlbumSort? = null,
        val filter: LibraryFilter = LibraryFilter(),
    ) : ServerRoute
    data object Playlists : ServerRoute
    data class Album(val album: ServerAlbum) : ServerRoute
    data class Artist(val artist: ServerArtist) : ServerRoute
    data class Playlist(val playlist: ServerPlaylist) : ServerRoute
}

internal val sortLabels = mapOf(
    AlbumSort.Recent to Res.string.nd_sort_recent,
    AlbumSort.Name to Res.string.nd_sort_name,
    AlbumSort.Artist to Res.string.nd_sort_artist,
    AlbumSort.Year to Res.string.nd_sort_year,
    AlbumSort.Random to Res.string.nd_sort_random,
    AlbumSort.MostPlayed to Res.string.nd_sort_most_played,
    AlbumSort.Starred to Res.string.nd_sort_starred,
)

/** The pages opened over a server page, last on top; empty shows the page itself. */
internal class ServerNavigation {
    private val routes = MutableStateFlow<List<ServerRoute>>(emptyList())
    val stack: StateFlow<List<ServerRoute>> = routes.asStateFlow()

    fun push(route: ServerRoute) = routes.update { it + route }

    fun pop() = routes.update { it.dropLast(1) }

    /** Opens [target] alone over the page; [ServerReveal.Root] goes back to the page. */
    fun reveal(target: ServerReveal) {
        routes.value = listOfNotNull(
            when (target) {
                is ServerReveal.Album -> ServerRoute.Album(target.album)
                is ServerReveal.Artist -> ServerRoute.Artist(target.artist)
                is ServerReveal.Playlist -> ServerRoute.Playlist(target.playlist)
                is ServerReveal.Genre -> ServerRoute.Browse(target.genre.name, BrowseKind.Albums, filter = LibraryFilter(genre = target.genre))
                ServerReveal.Root -> null
            },
        )
    }

    /** Swaps the newest page of [playlist] for its new state, or opens it when it is not open. */
    fun showPlaylist(playlist: ServerPlaylist, openIfMissing: Boolean) = routes.update { stack ->
        val at = stack.indexOfLast { it is ServerRoute.Playlist && it.playlist.id == playlist.id }
        when {
            at >= 0 -> stack.toMutableList().apply { set(at, ServerRoute.Playlist(playlist)) }
            openIfMissing -> stack + ServerRoute.Playlist(playlist)
            else -> stack
        }
    }

    fun closePlaylist(playlistId: String) = routes.update { stack ->
        stack.filterNot { it is ServerRoute.Playlist && it.playlist.id == playlistId }
    }

    /** The name a play from the top page is credited to in the queue. */
    fun playedFrom(): String? = when (val route = routes.value.lastOrNull()) {
        is ServerRoute.Album -> route.album.name
        is ServerRoute.Artist -> route.artist.name
        is ServerRoute.Playlist -> route.playlist.name
        is ServerRoute.Browse -> route.title
        else -> null
    }
}
