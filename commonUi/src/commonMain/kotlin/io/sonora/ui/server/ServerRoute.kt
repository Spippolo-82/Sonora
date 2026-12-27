package io.sonora.ui.server

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.ServerAccount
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

    /** An album, artist or playlist on the common pages; [coverId] is its picture where the entity has no address for one. */
    class Entity(entity: CanonicalEntity, val coverId: String? = null) : ServerRoute {
        var entity by mutableStateOf(entity)
    }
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
internal class ServerNavigation(private val account: ServerAccount) {
    private val routes = MutableStateFlow<List<ServerRoute>>(emptyList())
    val stack: StateFlow<List<ServerRoute>> = routes.asStateFlow()

    fun push(route: ServerRoute) = routes.update { it + route }

    fun open(album: ServerAlbum) = push(ServerRoute.Entity(album.canonical(account), album.coverId))

    fun open(artist: ServerArtist) = push(ServerRoute.Entity(artist.canonical(account), artist.coverId))

    fun open(playlist: ServerPlaylist) = push(ServerRoute.Entity(playlist.canonical(account), playlist.coverId))

    fun pop() = routes.update { it.dropLast(1) }

    /** Opens [target] alone over the page; [ServerReveal.Root] goes back to the page. */
    fun reveal(target: ServerReveal) {
        routes.value = emptyList()
        when (target) {
            is ServerReveal.Album -> open(target.album)
            is ServerReveal.Artist -> open(target.artist)
            is ServerReveal.Playlist -> open(target.playlist)
            is ServerReveal.Entity -> push(ServerRoute.Entity(target.entity))
            is ServerReveal.Genre -> push(ServerRoute.Browse(target.genre.name, BrowseKind.Albums, filter = LibraryFilter(genre = target.genre)))
            ServerReveal.Root -> Unit
        }
    }

    /** The name a play from the top page is credited to in the queue. */
    fun playedFrom(): String? = when (val route = routes.value.lastOrNull()) {
        is ServerRoute.Browse -> route.title
        else -> null
    }
}
