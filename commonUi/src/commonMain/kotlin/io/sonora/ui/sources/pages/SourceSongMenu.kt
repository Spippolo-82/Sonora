package io.sonora.ui.sources.pages

import androidx.compose.runtime.Composable
import io.sonora.core.design.MenuEntry
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.YouTubeSource
import io.sonora.ui.playlists.LocalPlaylistAdder
import io.sonora.ui.playlists.lastPlaylistName
import io.sonora.ui.sources.toVideo
import io.ymusic.player.PlayableItem
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalDownloadLauncher
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.SwipeAction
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
import org.jetbrains.compose.resources.stringResource

private class SongLabels(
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
)

/** The menu and swipes of a song of any source: only what its source declares. [open] shows an album's or artist's page; on the page of [album] it is not offered again. */
@Composable
internal fun rememberSourceSongMenu(actions: SourceActions, open: (CanonicalEntity) -> Unit, album: MediaUri? = null): (CanonicalTrack) -> ItemActions {
    val adder = LocalPlaylistAdder.current
    val formats = LocalDownloadLauncher.current
    val labels = SongLabels(
        play = stringResource(Res.string.menu_play),
        next = stringResource(Res.string.queue_next),
        last = stringResource(Res.string.queue_last),
        radio = stringResource(Res.string.menu_start_radio),
        addToPlaylist = stringResource(Res.string.menu_add_to_playlist),
        quickAdd = lastPlaylistName(adder)?.let { stringResource(Res.string.playlist_quick_add, it) },
        goToAlbum = stringResource(Res.string.menu_go_to_album),
        goToArtist = stringResource(Res.string.menu_go_to_artist),
        download = stringResource(Res.string.cd_download),
        share = stringResource(Res.string.cd_share),
    )
    val trackActions = rememberTrackActionMaker(actions.graph)
    val sources = actions.graph.core.sources
    return { track ->
        val load: suspend () -> List<PlayableItem> = { actions.items(listOf(track)) }
        val radio = actions.radio(track)
        // YouTube keeps no file as it is: its songs go through the picker of formats.
        val download = actions.download(listOf(track)) ?: formats?.takeIf { track.uri.sourceType == YouTubeSource.SOURCE_TYPE }?.let { { it.launch(track.toVideo()) } }
        val share = actions.share(track)
        val entries = buildList {
            add(MenuEntry(labels.play, MenuIcons.Play) { actions.play(listOf(track), 0) })
            add(MenuEntry(labels.next, MenuIcons.PlayNext) { actions.queue(listOf(track), next = true) })
            add(MenuEntry(labels.last, MenuIcons.AddToQueue) { actions.queue(listOf(track), next = false) })
            radio?.let { add(MenuEntry(labels.radio, MenuIcons.Radio, it)) }
            adder?.let { add(MenuEntry(labels.addToPlaylist, MenuIcons.AddToPlaylist) { it.open(load) }) }
            if (adder != null && labels.quickAdd != null) add(MenuEntry(labels.quickAdd, MenuIcons.QuickAddToPlaylist) { adder.quickAdd(load) })
            track.albumPage(sources)?.takeIf { it.uri != album }?.let { add(MenuEntry(labels.goToAlbum, MenuIcons.GoToAlbum) { open(it) }) }
            track.artistPage(sources)?.let { artist -> add(MenuEntry(labels.goToArtist, MenuIcons.GoToArtist) { open(artist) }) }
            download?.let { add(MenuEntry(labels.download, MenuIcons.Download, it)) }
            share?.let { add(MenuEntry(labels.share, MenuIcons.Share, it)) }
        }
        // Share is this menu's own, so the feature's entry counts as taken even where the source makes no link.
        val taken = entries + MenuEntry(labels.share, MenuIcons.Share) {}
        ItemActions(
            entries + trackActions(track, taken),
            title = track.title,
            subtitle = track.artistAndAlbum(),
            swipe = buildMap {
                put(SwipeAction.PlayNext) { actions.queue(listOf(track), next = true) }
                put(SwipeAction.AddToQueue) { actions.queue(listOf(track), next = false) }
                radio?.let { put(SwipeAction.Radio, it) }
                adder?.let { put(SwipeAction.AddToPlaylist) { it.open(load) } }
                download?.let { put(SwipeAction.Download, it) }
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
            mark = track.uri,
            art = { track.artworkUrl },
            liked = track.favorite,
        )
    }
}

internal fun CanonicalTrack.artistNames(): String? = artists.joinToString(", ") { it.name }.ifEmpty { null }

internal fun CanonicalTrack.artistAndAlbum(): String? = listOfNotNull(artistNames(), album?.title).joinToString(" · ").ifEmpty { null }
