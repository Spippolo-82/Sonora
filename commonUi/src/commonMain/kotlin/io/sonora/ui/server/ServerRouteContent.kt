package io.sonora.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.sonora.core.design.MenuEntry
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.SongSort
import io.ymusic.ui.ItemActions
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.ServerPage
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.lib_album_artists
import io.ymusic.ui.resources.lib_genres
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_delete_playlist
import io.ymusic.ui.resources.menu_remove_from_playlist
import io.ymusic.ui.resources.menu_rename
import io.ymusic.ui.resources.nd_songs
import io.ymusic.ui.resources.nd_sort_starred
import io.ymusic.ui.resources.nd_tab_albums
import io.ymusic.ui.resources.nd_tab_artists
import io.ymusic.ui.resources.nd_tab_playlists
import io.ymusic.ui.resources.smart_edit
import io.ymusic.ui.server.BrowseKind
import io.ymusic.ui.server.MixShelf
import io.ymusic.ui.server.ServerBrowsePage
import io.ymusic.ui.server.ServerGenresPage
import io.ymusic.ui.server.ServerLibraryTiles
import io.ymusic.ui.server.ServerShowcase
import io.ymusic.ui.server.libraryEntries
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
    val onAlbum: (ServerAlbum) -> Unit = { navigation.push(ServerRoute.Album(it)) }
    val onArtist: (ServerArtist) -> Unit = { navigation.push(ServerRoute.Artist(it)) }
    val back = { navigation.pop() }
    val shareLabel = stringResource(Res.string.cd_share)
    when (route) {
        null -> ServerRootPage(page, context, radioSeed)
        is ServerRoute.Albums -> {
            val favorites = route.sort == AlbumSort.Starred && server.filtersAlbums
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
            ArtistsTab(server, albumArtists = true, onOpen = onArtist)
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
            ) { navigation.push(ServerRoute.Playlist(it)) }
        }
        is ServerRoute.Album -> SongsDetail(
            server,
            key = route.album.id,
            load = { server.albumSongs(route.album.id) },
            title = route.album.name,
            subtitle = route.album.artist,
            onSubtitle = route.album.artistId?.let { id ->
                { navigation.push(ServerRoute.Artist(ServerArtist(id, route.album.artist.orEmpty(), null))) }
            },
            year = route.album.year,
            coverId = route.album.coverId,
            placeholder = Symbols.Outlined.Album,
            showArtists = false,
            onPlay = play,
            offline = offline,
            onDownload = download,
            onBack = back,
            songMenu = { _, song -> context.songMenu(song) },
            menu = context.sharer?.let { sharer -> ItemActions(listOf(MenuEntry(shareLabel, MenuIcons.Share) { sharer.album(route.album) }), title = route.album.name) },
            starAlbumId = route.album.id.takeIf { server.starsAlbums },
            rateAlbum = route.album,
            onError = holder::fail,
        )
        is ServerRoute.Playlist -> ServerPlaylistPage(route.playlist, context, offline)
        is ServerRoute.Artist -> ArtistDetail(
            server,
            route.artist,
            onAlbum = onAlbum,
            onArtist = onArtist,
            onPlay = play,
            onBack = back,
            onShare = context.sharer?.let { sharer -> { picture -> sharer.artist(route.artist, picture) } },
        )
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
            navigation.push(ServerRoute.Playlist(it))
        }
    }
    when (page) {
        ServerPage.Home -> ServerHome(
            server,
            showcase = {
                ServerShowcase(server, graph.logger?.fork("server-home"), onAlbum = { navigation.push(ServerRoute.Album(it)) }, onPlay = context.play)
            },
            mixes = { MixShelf(server, radioSeed != null, mixing) { mix -> holder.playMix(mix, radioSeed, navigation::playedFrom) } },
            playlists = { playlistShelf("server-home") },
            onAlbum = { navigation.push(ServerRoute.Album(it)) },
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
        ServerPage.Search -> SearchTab(
            server,
            onAlbum = { navigation.push(ServerRoute.Album(it)) },
            onArtist = { navigation.push(ServerRoute.Artist(it)) },
            onPlay = context.play,
        )
    }
}

/** A playlist's page: its songs, its rename / delete / rules menu, and per song Add to and Remove from playlist. */
@Composable
private fun ServerPlaylistPage(playlist: ServerPlaylist, context: ServerBrowserContext, offline: Set<String>) {
    val server = context.server
    val holder = context.holder
    val playlistEdits = holder.playlistEdits
    val addToPlaylistLabel = stringResource(Res.string.menu_add_to_playlist)
    val removeFromPlaylistLabel = stringResource(Res.string.menu_remove_from_playlist)
    val renameLabel = stringResource(Res.string.menu_rename)
    val deleteLabel = stringResource(Res.string.menu_delete_playlist)
    val editRulesLabel = stringResource(Res.string.smart_edit)
    val shareLabel = stringResource(Res.string.cd_share)
    val share = context.sharer?.let { sharer -> MenuEntry(shareLabel, MenuIcons.Share) { sharer.playlist(playlist) } }
    SongsDetail(
        server,
        key = playlist.id to (playlistEdits?.version ?: 0),
        load = { server.playlistSongs(playlist.id) },
        title = playlist.name,
        subtitle = null,
        onSubtitle = null,
        year = null,
        coverId = null,
        placeholder = Symbols.AutoMirrored.Outlined.QueueMusic,
        showArtists = true,
        onPlay = context.play,
        offline = offline,
        onDownload = context.download,
        onBack = { context.navigation.pop() },
        menu = listOfNotNull(
            MenuEntry(editRulesLabel, MenuIcons.Edit) { holder.editSmart(playlist) }.takeIf { playlist.smart && holder.smartPlaylists != null && playlistEdits != null },
            MenuEntry(renameLabel, MenuIcons.Rename) { holder.rename(playlist) }.takeIf { playlistEdits != null },
            MenuEntry(deleteLabel, MenuIcons.Delete) { holder.delete(playlist) }.takeIf { playlistEdits != null },
            share,
        ).takeIf { it.isNotEmpty() }?.let { ItemActions(it, title = playlist.name) },
        songMenu = { index, song ->
            if (playlist.smart) {
                context.songMenu(song)
            } else {
                playlistEdits?.let { edits ->
                    ItemActions(
                        listOf(
                            MenuEntry(addToPlaylistLabel, MenuIcons.AddToPlaylist) { edits.open(server, listOf(song.id)) },
                            MenuEntry(removeFromPlaylistLabel, MenuIcons.RemoveFromPlaylist) { holder.removeFromPlaylist(playlist.id, index) },
                        ),
                        title = song.title,
                        subtitle = song.artist,
                        swipe = context.songMenu(song).swipe,
                    )
                } ?: context.songMenu(song)
            }
        },
    )
}
