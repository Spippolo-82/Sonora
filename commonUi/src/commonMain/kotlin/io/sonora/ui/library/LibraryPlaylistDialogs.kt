package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.core.spi.playlists.SmartSort
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.Playlist
import io.ymusic.ui.AppGraph
import io.ymusic.ui.SmartPlaylistSheet
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.playlist_rename_confirm
import io.ymusic.ui.resources.playlist_rename_title
import org.jetbrains.compose.resources.stringResource

/** The Playlists tab's open dialog, if any: create / rename / delete (user playlists only), arrange, and the rule
 *  playlists' editor and delete. */
@Stable
internal class PlaylistDialogs {
    var showCreate by mutableStateOf(false)
    var renaming by mutableStateOf<Playlist?>(null)
    var deleting by mutableStateOf<Playlist?>(null)
    var arranging by mutableStateOf(false)

    /** The rule playlist being edited; an id of 0 is a new one. */
    var editingRule by mutableStateOf<SmartPlaylist?>(null)
    var deletingRule by mutableStateOf<SmartPlaylist?>(null)

    fun newRule() {
        editingRule = SmartPlaylist(0L, "", emptyList(), true, SmartSort.Random, 0)
    }
}

/** Shows [dialogs]' open dialog. [open] reads the opened playlist (id, name); [onOpen] replaces it. */
@Composable
internal fun PlaylistDialogsHost(
    dialogs: PlaylistDialogs,
    store: BetterMediaStore,
    graph: AppGraph,
    content: LibraryContent,
    loads: PlaylistLoads,
    open: () -> Pair<Long, String>?,
    onOpen: (Pair<Long, String>?) -> Unit,
) {
    dialogs.editingRule?.let { rule ->
        SmartPlaylistSheet(
            graph,
            initial = rule.takeIf { it.id != 0L },
            onDismiss = { dialogs.editingRule = null },
            library = content.songs,
            onSaved = { saved -> if (open()?.first == saved.id) onOpen(if (saved.onlyDevice) saved.id to saved.name else null) },
        )
    }
    dialogs.deletingRule?.let { rule ->
        DeletePlaylistDialog(
            rule.name,
            onDismiss = { dialogs.deletingRule = null },
            delete = {
                graph.smartPlaylists.delete(rule.id)
                if (open()?.first == rule.id) onOpen(null)
            },
        )
    }
    if (dialogs.showCreate) {
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_create_title),
            confirmLabel = stringResource(Res.string.playlist_create_confirm),
            initial = "",
            existingNames = loads.userLists.orEmpty().map { it.first.name },
            onDismiss = { dialogs.showCreate = false },
            onConfirm = { name -> store.createPlaylist(name); loads.refreshTick++ },
        )
    }
    dialogs.renaming?.let { pl ->
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_rename_title),
            confirmLabel = stringResource(Res.string.playlist_rename_confirm),
            initial = pl.name,
            // The playlist's own current name isn't a collision (renaming with no change / just casing).
            existingNames = loads.userLists.orEmpty().map { it.first.name }.filter { !it.equals(pl.name, ignoreCase = true) },
            onDismiss = { dialogs.renaming = null },
            onConfirm = { name -> store.renamePlaylist(pl.id, name); loads.refreshTick++ },
        )
    }
    dialogs.deleting?.let { pl ->
        DeletePlaylistDialog(
            pl.name,
            onDismiss = { dialogs.deleting = null },
            delete = {
                store.deletePlaylist(pl.id)
                if (open()?.first == pl.id) onOpen(null)
                loads.refreshTick++
            },
        )
    }
}
