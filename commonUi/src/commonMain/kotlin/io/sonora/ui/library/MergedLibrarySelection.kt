package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import io.sonora.core.design.MenuEntry
import io.sonora.core.marks.MarkedItem
import io.sonora.ui.playlists.LocalPlaylistAdder
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SelectionBar
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_add_to_playlist
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.menu_play
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.toLocalMedia
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.error.errorCode

/**
 * The Library's selection bar over its songs, in the chips' place: close · "N selected" · Select all · Add to
 * playlist · Download (songs their source lets be kept) · ⋮ (Play, Queue next, Queue last). Each acts on the picked songs of
 * [hits] in their listed order, every source's together.
 */
@Composable
internal fun LibrarySelectionBar(graph: AppGraph, coordinator: PlaybackCoordinator, selection: MultiSelection<String>, hits: List<SearchHit>) {
    val songs = hits.filter { it.track != null }
    val picked = songs.filter { it.key in selection.selected }
    val ids = songs.map { it.key }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val adder = LocalPlaylistAdder.current
    val download = libraryDownloadAll(graph, coordinator, picked)
    val play = rememberLibraryPlayer(graph, coordinator, picked)
    val queue: (Boolean) -> Unit = { next ->
        scope.launch {
            try {
                val items = libraryItems(picked, graph)
                if (next) coordinator.player.addToPlayNext(items) else coordinator.player.add(items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = TechnicalException("E60097", "the Library's picked songs failed to queue", cause = e)
                graph.logger?.fork("merged-library")?.log(Logger.Level.WARN, "the Library's picked songs failed to queue", failure)
                snackbar(errorText(failure.errorCode() ?: failure.code).load())
            }
        }
        selection.end()
    }
    SelectionBar(picked.size, selection.allSelected(ids), selection::end, { selection.toggleAll(ids) }) {
        adder?.let {
            ActionIcon(Symbols.AutoMirrored.Filled.PlaylistAdd, stringResource(Res.string.cd_add_to_playlist)) {
                it.open { libraryItems(picked, graph) }
                selection.end()
            }
        }
        if (download != null) {
            ActionIcon(MenuIcons.Download, stringResource(Res.string.cd_download)) {
                download()
                selection.end()
            }
        }
        MoreMenu(
            ItemActions(
                listOf(
                    MenuEntry(stringResource(Res.string.menu_play), MenuIcons.Play) {
                        play(0, null)
                        selection.end()
                    },
                    MenuEntry(stringResource(Res.string.queue_next), MenuIcons.PlayNext) { queue(true) },
                    MenuEntry(stringResource(Res.string.queue_last), MenuIcons.AddToQueue) { queue(false) },
                ),
                marks = picked.mapNotNull { it.marked(graph) },
            ),
            inFocusableItem = false,
        )
    }
}

private fun SearchHit.marked(graph: AppGraph): MarkedItem? = when (val song = track) {
    is LibraryTrack.Local -> graph.tracks.uriOf(song.song.toLocalMedia())?.let(::MarkedItem)
    else -> rated?.let { MarkedItem(it, liked, stars) }
}
