package io.sonora.ui.nowplaying

import androidx.compose.runtime.Composable
import io.ymusic.player.Player
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.LocalAddToMixedPlaylist
import io.ymusic.ui.LocalUndoSnackbar
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SelectionBar
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_add_to_mixed
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.resources.queue_removed
import io.ymusic.ui.resources.remove_from_queue
import org.jetbrains.compose.resources.stringResource

/** The queue's selection mode bar: close · "N selected" · select all · play next · add to a mixed playlist · remove. */
@Composable
internal fun QueueSelectionBar(coordinator: PlaybackCoordinator, selection: MultiSelection<Int>, count: Int) {
    val player = coordinator.player
    val all = (0 until count).toList()
    val showUndo = LocalUndoSnackbar.current
    val removedLabel = stringResource(Res.string.queue_removed)
    val addToMixed = LocalAddToMixedPlaylist.current
    val selected = selection.selected.filter { it in 0 until count }.sorted()
    SelectionBar(selected.size, selection.allSelected(all), onClose = selection::end, onToggleSelectAll = { selection.toggleAll(all) }) {
        ActionIcon(MenuIcons.PlayNext, stringResource(Res.string.queue_next)) {
            playNext(player, selected)
            selection.end()
        }
        if (addToMixed != null) {
            ActionIcon(MenuIcons.AddToMixed, stringResource(Res.string.menu_add_to_mixed)) {
                val items = player.queue.value.items
                val picked = selected.mapNotNull { items.getOrNull(it) }
                addToMixed { picked }
                selection.end()
            }
        }
        ActionIcon(MenuIcons.Remove, stringResource(Res.string.remove_from_queue)) {
            removeAll(coordinator, selected)?.let { showUndo(removedLabel, it) }
            selection.end()
        }
    }
}

/** Queues [indices] next, in their order: each is found again by identity, as every move shifts the others. */
private fun playNext(player: Player, indices: List<Int>) {
    val current = player.queue.value.currentIndex
    val refs = player.queue.value.items.let { items -> indices.filter { it != current }.mapNotNull { items.getOrNull(it) } }
    refs.forEach { ref ->
        val at = player.queue.value.items.indexOfFirst { it === ref }
        if (at >= 0) player.moveToPlayNext(at)
    }
}

/** Takes [indices] out of the queue, last first; the returned block puts them all back in their places. */
private fun removeAll(coordinator: PlaybackCoordinator, indices: List<Int>): (() -> Unit)? {
    val undos = indices.sortedDescending().mapNotNull { coordinator.removeFromQueueUndoable(it) }
    if (undos.isEmpty()) return null
    return { undos.asReversed().forEach { it() } }
}
