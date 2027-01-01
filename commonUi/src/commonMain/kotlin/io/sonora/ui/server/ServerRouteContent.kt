package io.sonora.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.home.FavoriteAlbumsShelf
import io.sonora.ui.home.FavoriteArtistOpeners
import io.sonora.ui.home.FavoriteArtistsShelf
import io.sonora.ui.library.LocalCanonicalOpener
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.sources.pages.PlaylistChanges
import io.sonora.ui.sources.pages.SourceEntityPage
import io.ymusic.ui.ServerPage
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.auto_favorite_albums
import io.ymusic.ui.resources.home_favorite_artists
import io.ymusic.ui.resources.lib_album_artists
import io.ymusic.ui.resources.lib_genres
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.nd_songs
import io.ymusic.ui.resources.nd_sort_starred
import io.ymusic.ui.resources.nd_tab_albums
import io.ymusic.ui.resources.nd_tab_artists
import io.ymusic.ui.resources.nd_tab_playlists
import io.ymusic.ui.server.BrowseKind
import io.ymusic.ui.server.MixShelf
import io.ymusic.ui.server.ServerBrowsePage
import io.ymusic.ui.server.ServerGenresPage
import io.ymusic.ui.server.ServerLibraryTiles
import io.ymusic.ui.server.ServerShowcase
import io.ymusic.ui.server.libraryEntries
import io.ymusic.ui.serverSourceKey
import org.jetbrains.compose.resources.stringResource

/** The page on top: [page] itself when [route] is null, else the route's page. */
@Composable
internal fun ServerRouteContent(route: ServerRoute?, page: ServerPage, context: ServerBrowserContext, radioSeed: String?) {
    val server = context.server
    val holder = context.holder
    val navigation = context.navigation
    val graph = context.graph
    val play = context.play
    val download = context.download
    val playlistEdits = holder.playlistEdits
    val smartPlaylists = holder.smartPlaylists
    val offline by holder.offline.collectAsState()
    val onAlbum: (ServerAlbum) -> Unit = navigation::open
    val onArtist: (ServerArtist) -> Unit = navigation::open
    val back = { navigation.pop() }
    when (route) {
        null -> ServerRootPage(page, context, radioSeed)
        is ServerRoute.Albums -> {
            val favorites = route.sort == AlbumSort.Starred
            DetailHeader(stringResource(route.sort?.let(sortLabels::getValue) ?: Res.string.nd_tab_albums), null, back)
            ServerBrowsePage(
                server,
                initialKind = BrowseKind.Albums,
                initialSongSort = null,
                initialAlbumSort = route.sort.takeUnless { favorites },
                lockedFilter = LibraryFilter(starred = favorites),
                onAlbum = onAlbum,
                onArtist = onArtist,
                onPlay = play,
                onDownload = download,
                offline = offline,
            )
        }
        ServerRoute.Artists -> {
            DetailHeader(stringResource(Res.string.nd_tab_artists), null, back)
            ServerBrowsePage(
                server,
                initialKind = BrowseKind.Artists,
                initialSongSort = null,
                initialAlbumSort = null,
                lockedFilter = LibraryFilter(),
                onAlbum = onAlbum,
                onArtist = onArtist,
                onPlay = play,
                onDownload = download,
                offline = offline,
            )
        }
        ServerRoute.AlbumArtists -> {
            DetailHeader(stringResource(Res.string.lib_album_artists), null, back)
            ServerBrowsePage(
                server,
                initialKind = BrowseKind.Artists,
                initialSongSort = null,
                initialAlbumSort = null,
                lockedFilter = LibraryFilter(),
                onAlbum = onAlbum,
                onArtist = onArtist,
                onPlay = play,
                onDownload = download,
                offline = offline,
                albumArtists = true,
            )
        }
        ServerRoute.Genres -> {
            DetailHeader(stringResource(Res.string.lib_genres), null, back)
            ServerGenresPage(server) { genre ->
                navigation.push(ServerRoute.Browse(genre.name, BrowseKind.Albums, filter = LibraryFilter(genre = genre)))
            }
        }
        is ServerRoute.Browse -> {
            DetailHeader(route.title, null, back)
            ServerBrowsePage(
                server,
                initialKind = route.kind,
                initialSongSort = route.songSort,
                initialAlbumSort = route.albumSort,
                lockedFilter = route.filter,
                onAlbum = onAlbum,
                onArtist = onArtist,
                onPlay = play,
                onDownload = download,
                offline = offline,
            )
        }
        ServerRoute.Playlists -> {
            DetailHeader(stringResource(Res.string.nd_tab_playlists), null, back)
            PlaylistsTab(
                server,
                version = playlistEdits?.version ?: 0,
                onNew = if (playlistEdits != null) ({ holder.create(true) }) else null,
                onNewSmart = if (smartPlaylists != null) holder::newSmart else null,
                onOpen = navigation::open,
            )
        }
        is ServerRoute.Entity -> key(route) {
            SourceEntityPage(
                graph,
                context.coordinator,
                route.entity.withArtwork(rememberCover(server, route.coverId)),
                open = { navigation.push(ServerRoute.Entity(it)) },
                onEdited = { route.entity = it },
                onBack = back,
                playlists = PlaylistChanges(playlistEdits?.version ?: 0) { playlistEdits?.changed() },
            )
        }
    }
}

/** The server page itself, with nothing opened over it. */
@Composable
private fun ServerRootPage(page: ServerPage, context: ServerBrowserContext, radioSeed: String?) {
    val server = context.server
    val holder = context.holder
    val navigation = context.navigation
    val graph = context.graph
    val mixing by holder.mixing.collectAsState()
    val favoritesLabel = stringResource(Res.string.nd_sort_starred)
    val albumsLabel = stringResource(Res.string.nd_tab_albums)
    val artistsLabel = stringResource(Res.string.home_favorite_artists)
    val favoriteAlbumsLabel = stringResource(Res.string.auto_favorite_albums)
    val only = remember(server) { ActiveSources.only(serverSourceKey(server.account)) }
    val songsLabel = stringResource(Res.string.nd_songs)
    val recentLabel = stringResource(Res.string.lib_recently_played)
    val playlistShelf: @Composable (String) -> Unit = { logTag ->
        PlaylistShelf(
            server,
            graph.logger?.fork(logTag),
            version = holder.playlistEdits?.version ?: 0,
            onNew = if (holder.playlistEdits != null) ({ holder.create(true) }) else null,
            onNewSmart = if (holder.playlistEdits != null && holder.smartPlaylists != null) holder::newSmart else null,
            onSeeAll = { navigation.push(ServerRoute.Playlists) },
        ) {
            navigation.open(it)
        }
    }
    when (page) {
        ServerPage.Home -> ServerHome(
            server,
            showcase = {
                ServerShowcase(server, graph.logger?.fork("server-home"), onAlbum = navigation::open, onPlay = context.play)
            },
            mixes = { MixShelf(server, graph.marks, radioSeed != null, mixing) { mix -> holder.playMix(mix, radioSeed, navigation::playedFrom) } },
            playlists = { playlistShelf("server-home") },
            favoriteAlbums = {
                FavoriteAlbumsShelf(graph, server, only, emptyList(), SHELF_SIZE, navigation::open, onLocalAlbum = {}, LocalCanonicalOpener.current) {
                    navigation.push(ServerRoute.Browse(favoriteAlbumsLabel, BrowseKind.Albums, filter = LibraryFilter(starred = true)))
                }
            },
            artists = {
                val opener = LocalCanonicalOpener.current
                val openers = remember(navigation, opener) { FavoriteArtistOpeners(navigation::open, onLocal = {}, opener) }
                FavoriteArtistsShelf(graph, server, only, emptyList(), SHELF_SIZE, openers) {
                    navigation.push(ServerRoute.Browse(artistsLabel, BrowseKind.Artists, filter = LibraryFilter(starred = true)))
                }
            },
            onAlbum = navigation::open,
            onSeeAll = { navigation.push(ServerRoute.Albums(it)) },
        )
        ServerPage.Library -> ServerLibraryTiles(
            libraryEntries(
                server,
                onFavorites = { navigation.push(ServerRoute.Browse(favoritesLabel, BrowseKind.Songs, filter = LibraryFilter(starred = true))) },
                onAlbums = { navigation.push(ServerRoute.Browse(albumsLabel, BrowseKind.Albums)) },
                onSongs = { navigation.push(ServerRoute.Browse(songsLabel, BrowseKind.Songs)) },
                onArtists = { navigation.push(ServerRoute.Artists) },
                onAlbumArtists = { navigation.push(ServerRoute.AlbumArtists) },
                onGenres = { navigation.push(ServerRoute.Genres) },
                onRecentlyPlayed = { navigation.push(ServerRoute.Browse(recentLabel, BrowseKind.Songs, songSort = SongSort.RecentlyPlayed)) },
                onPlaylists = { navigation.push(ServerRoute.Playlists) },
            ),
        ) {
            playlistShelf("server-library")
        }
    }
}
