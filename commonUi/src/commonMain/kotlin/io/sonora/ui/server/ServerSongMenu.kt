package io.sonora.ui.server

import androidx.compose.runtime.Composable
import io.sonora.core.design.MenuEntry
import io.sonora.core.model.AlbumRef
import io.sonora.core.model.ArtistRef
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.TagEditorFeature
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.playlists.LocalPlaylistAdder
import io.sonora.ui.playlists.lastPlaylistName
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalSongActions
import io.ymusic.ui.MarkTarget
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.SwipeAction
import io.ymusic.ui.files.FolderLibraryServer
import io.ymusic.ui.rememberTrackActionMaker
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_go_to_album
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_play
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.playlist_quick_add
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.resources.tag_edit
import io.ymusic.ui.server.playable
import org.jetbrains.compose.resources.stringResource

/** The labels of a server song's menu, read once per composition. */
private class ServerSongLabels(
    val play: String,
    val next: String,
    val last: String,
    val radio: String,
    val addToPlaylist: String,
    val quickAdd: String?,
    val goToAlbum: String,
    val goToArtist: String,
    val download: String,
    val share: String,
    val editTags: String,
)

/** The overflow and swipe actions of a server song, as the Library's song menu offers them. */
@Composable
internal fun serverSongMenu(
    graph: AppGraph,
    holder: ServerStateHolder,
    navigation: ServerNavigation,
    download: ((List<ServerSong>) -> Unit)?,
    sharer: ServerSharer?,
): (ServerSong) -> ItemActions {
    val playlistAdder = LocalPlaylistAdder.current
    val labels = ServerSongLabels(
        play = stringResource(Res.string.menu_play),
        next = stringResource(Res.string.queue_next),
        last = stringResource(Res.string.queue_last),
        radio = stringResource(Res.string.menu_start_radio),
        addToPlaylist = stringResource(Res.string.menu_add_to_playlist),
        quickAdd = lastPlaylistName(playlistAdder)?.let { stringResource(Res.string.playlist_quick_add, it) },
        goToAlbum = stringResource(Res.string.menu_go_to_album),
        goToArtist = stringResource(Res.string.menu_go_to_artist),
        download = stringResource(Res.string.cd_download),
        share = stringResource(Res.string.cd_share),
        editTags = stringResource(Res.string.tag_edit),
    )
    val songActions = LocalSongActions.current
    val tagEditor = graph.core.features.get<TagEditorFeature>()
    val trackActions = rememberTrackActionMaker(graph)
    val server = holder.server
    val playlistEdits = holder.playlistEdits
    return { song ->
        val load: suspend () -> List<PlayableItem> = { server.playable(listOf(song)) }
        val addToPlaylist = playlistAdder?.let { adder -> { adder.open(load) } }
            ?: playlistEdits?.let { edits -> { edits.open(server, listOf(song.id)) } }
        val editTags = (server as? FolderLibraryServer)?.takeIf { songActions != null && tagEditor != null }?.tagTarget(song.id, tagEditor!!)
        val share = sharer?.let { { it.song(song) } }
        val entries = buildList {
            add(MenuEntry(labels.play, MenuIcons.Play) { holder.play(listOf(song), 0, null, navigation.playedFrom()) })
            add(MenuEntry(labels.next, MenuIcons.PlayNext) { holder.queue(song, true) })
            add(MenuEntry(labels.last, MenuIcons.AddToQueue) { holder.queue(song, false) })
            add(MenuEntry(labels.radio, MenuIcons.Radio) { holder.radio(song) })
            addToPlaylist?.let { add(MenuEntry(labels.addToPlaylist, MenuIcons.AddToPlaylist, it)) }
            if (playlistAdder != null && labels.quickAdd != null) add(MenuEntry(labels.quickAdd, MenuIcons.QuickAddToPlaylist) { playlistAdder.quickAdd(load) })
            song.albumId?.let { id -> add(MenuEntry(labels.goToAlbum, MenuIcons.GoToAlbum) { navigation.push(ServerRoute.Album(song.albumOf(id))) }) }
            song.artistId?.let { id ->
                add(MenuEntry(labels.goToArtist, MenuIcons.GoToArtist) { navigation.push(ServerRoute.Artist(ServerArtist(id, song.artist.orEmpty(), null))) })
            }
            download?.let { add(MenuEntry(labels.download, MenuIcons.Download) { it(listOf(song)) }) }
            share?.let { add(MenuEntry(labels.share, MenuIcons.Share, it)) }
            editTags?.let { target -> add(MenuEntry(labels.editTags, MenuIcons.EditTags) { songActions!!.editTags(target) }) }
        }
        ItemActions(
            entries + trackActions(song.canonical(holder), entries),
            title = song.title,
            subtitle = listOfNotNull(song.artist, song.album).joinToString(" · ").ifEmpty { null },
            swipe = buildMap {
                put(SwipeAction.PlayNext) { holder.queue(song, true) }
                put(SwipeAction.AddToQueue) { holder.queue(song, false) }
                put(SwipeAction.Favorite) { holder.toggleStar(song) }
                put(SwipeAction.Radio) { holder.radio(song) }
                addToPlaylist?.let { put(SwipeAction.AddToPlaylist, it) }
                download?.let { put(SwipeAction.Download) { it(listOf(song)) } }
                share?.let { put(SwipeAction.Share, it) }
            },
            kinds = mapOf(
                labels.next to SwipeAction.PlayNext,
                labels.last to SwipeAction.AddToQueue,
                labels.radio to SwipeAction.Radio,
                labels.addToPlaylist to SwipeAction.AddToPlaylist,
                labels.download to SwipeAction.Download,
                labels.share to SwipeAction.Share,
            ),
            mark = MarkTarget.Song(server, song.id),
            art = { song.coverId?.let { server.coverUrl(it, 300) } },
        )
    }
}

/** These actions with [extra] after their own entries. */
internal fun ItemActions.with(extra: List<MenuEntry>): ItemActions =
    ItemActions(entries + extra, checked, title, subtitle, swipe, kinds, videoKinds, mark, art, disabled)

private fun ServerSong.albumOf(id: String) = ServerAlbum(id, album ?: title, artist, artistId, year, songCount = 0, coverId = coverId)

private fun ServerSong.canonical(holder: ServerStateHolder): CanonicalTrack {
    val account = holder.server.account
    return CanonicalTrack(
        ServerSource.uri(account, MediaEntityType.Track, id),
        title,
        artists = listOfNotNull(artist?.let { ArtistRef(it, artistId?.let { a -> ServerSource.uri(account, MediaEntityType.Artist, a) }) }),
        album = album?.let { AlbumRef(it, albumId?.let { a -> ServerSource.uri(account, MediaEntityType.Album, a) }) },
        durationMs = durationMs,
    )
}
