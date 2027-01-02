package io.sonora.ui.library

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import io.sonora.core.design.MenuEntry
import io.sonora.core.marks.MarkedItem
import io.sonora.ui.playlists.LocalPlaylistAdder
import io.sonora.ui.sources.pages.SourceActions
import io.sonora.ui.widgets.playingBand
import io.ymusic.player.PlayableItem
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SelectionBar
import io.ymusic.ui.SelectionCheck
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemPress
import io.ymusic.ui.load
import io.ymusic.ui.multiSelectGesture
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_add_to_playlist
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_play
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.selectedItemFill
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.error.errorCode

/** What the ⋮ of a page does with all its songs together, as [load] gives them; [download] is null where none can be kept. */
@Composable
internal fun songsTogether(actions: SourceActions, download: (() -> Unit)?, load: suspend () -> List<PlayableItem>): List<MenuEntry> {
    val adder = LocalPlaylistAdder.current
    return listOfNotNull(
        MenuEntry(stringResource(Res.string.queue_next), MenuIcons.PlayNext) { actions.queue(next = true, load) },
        MenuEntry(stringResource(Res.string.queue_last), MenuIcons.AddToQueue) { actions.queue(next = false, load) },
        adder?.let { MenuEntry(stringResource(Res.string.menu_add_to_playlist), MenuIcons.AddToPlaylist) { it.open(load) } },
        download?.let { MenuEntry(stringResource(Res.string.cd_download), MenuIcons.Download, it) },
    )
}

/** What a selection bar does with the songs picked in a list, in their listed order: [load] gives them as queue items. */
internal class SongPicks(
    val marks: List<MarkedItem>,
    val download: (() -> Unit)?,
    /** Plays them where the list has its own way to; null plays what [load] gives. */
    val play: (() -> Unit)? = null,
    val load: suspend () -> List<PlayableItem>,
)

/**
 * The selection bar of a list of songs of any source: close · "N selected" · Select all · Add to playlist · Download ·
 * ⋮ (Play, Queue next, Queue last). [listed] are the keys of every song that can be picked.
 */
@Composable
internal fun SongPickBar(coordinator: PlaybackCoordinator, selection: MultiSelection<String>, listed: List<String>, picks: SongPicks) {
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val adder = LocalPlaylistAdder.current
    fun run(use: (List<PlayableItem>) -> Unit) {
        scope.launch {
            try {
                use(picks.load())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = TechnicalException("E60097", "the picked songs failed to play or queue", cause = e)
                coordinator.graph.logger?.fork("song-picks")?.log(Logger.Level.WARN, failure.message.orEmpty(), failure)
                snackbar(errorText(failure.errorCode() ?: failure.code).load())
            }
        }
        selection.end()
    }
    SelectionBar(listed.count { it in selection.selected }, selection.allSelected(listed), selection::end, { selection.toggleAll(listed) }) {
        adder?.let {
            ActionIcon(Symbols.AutoMirrored.Filled.PlaylistAdd, stringResource(Res.string.cd_add_to_playlist)) {
                it.open(picks.load)
                selection.end()
            }
        }
        picks.download?.let { download ->
            ActionIcon(MenuIcons.Download, stringResource(Res.string.cd_download)) {
                download()
                selection.end()
            }
        }
        MoreMenu(
            ItemActions(
                listOf(
                    MenuEntry(stringResource(Res.string.menu_play), MenuIcons.Play) {
                        val own = picks.play
                        if (own == null) {
                            run { coordinator.playItems(it) }
                        } else {
                            own()
                            selection.end()
                        }
                    },
                    MenuEntry(stringResource(Res.string.queue_next), MenuIcons.PlayNext) { run { coordinator.player.addToPlayNext(it) } },
                    MenuEntry(stringResource(Res.string.queue_last), MenuIcons.AddToQueue) { run { coordinator.player.add(it) } },
                ),
                marks = picks.marks,
            ),
            inFocusableItem = false,
        )
    }
}

/** A row's place in the [selection] of its list. */
internal class RowPick(val selection: MultiSelection<String>, val key: String) {
    val selecting: Boolean get() = selection.active
    val selected: Boolean get() = key in selection.selected
}

/** The [MultiSelection] of a page's songs, which lets go of the ones no longer among [listed]. */
@Composable
internal fun rememberSongSelection(page: Any, listed: List<String>): MultiSelection<String> {
    val selection = remember(page) { MultiSelection<String>() }
    LaunchedEffect(selection, listed) {
        selection.retain(listed.toSet())
        selection.forgetSelectAll()
    }
    return selection
}

/** A song row's press: a tap plays it, a long press picks it where there is a [pick] and opens [menu] where there is none. */
@Composable
internal fun Modifier.songPress(pick: RowPick?, playing: Boolean, menu: ItemActions?, onClick: () -> Unit): Modifier {
    if (pick == null) return playingBand(playing).itemContextClick().itemPress(onClick, menu)
    val selection = pick.selection
    return playingBand(playing && !pick.selected).then(if (pick.selected) Modifier.background(selectedItemFill()) else Modifier.itemContextClick())
        .multiSelectGesture(
            selecting = pick.selecting,
            selected = pick.selected,
            shape = RectangleShape,
            requestFocus = selection.focusTarget == pick.key,
            onFocusRequested = selection::focusHandled,
            onToggle = { selection.toggle(pick.key) },
            onStartSelection = { selection.start(pick.key) },
            onClick = onClick,
        )
}

/** The end of a song row: its check while songs are picked, else its [menu]. */
@Composable
internal fun SongRowEnd(pick: RowPick?, menu: ItemActions?, inFocusableItem: Boolean = true) {
    if (pick?.selecting == true) {
        SelectionCheck(pick.selected)
    } else if (menu != null && !menu.isEmpty) {
        MoreMenu(menu, inFocusableItem = inFocusableItem)
    }
}
