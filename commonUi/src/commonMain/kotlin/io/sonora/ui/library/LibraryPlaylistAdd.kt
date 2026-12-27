package io.sonora.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.ui.playlists.LocalPlaylistAdder
import io.sonora.ui.playlists.NewPlaylistSheet
import io.sonora.ui.playlists.PlaylistTarget
import io.sonora.ui.playlists.imports.PlaylistImportSheets
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.SheetSectionLabel
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.ui.AppGraph
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.PlaylistTransferDialogs
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.SmartPlaylistSheet
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberPlaylistTransferState
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.import_chip
import io.ymusic.ui.resources.library_playlist_add
import io.ymusic.ui.resources.library_playlist_backup
import io.ymusic.ui.resources.library_playlist_import_hint
import io.ymusic.ui.resources.library_playlist_restore
import io.ymusic.ui.resources.library_playlist_smart_hint
import io.ymusic.ui.resources.library_playlists_device
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.playlist_menu_import_device
import io.ymusic.ui.resources.smart_desc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The Playlists list's +: a new playlist (wherever it is kept), a smart one, an import, and the device playlists' backup. */
@Composable
internal fun LibraryPlaylistAdd(graph: AppGraph, onMixedPlaylist: (Long) -> Unit, onPlaylistImport: () -> Unit, onPlainCreated: () -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    var creatingPlain by remember { mutableStateOf(false) }
    var creatingSmart by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val store = graph.mediaStore
    val adder = LocalPlaylistAdder.current
    val import = graph.playlistImport
    val transfer = store?.let { rememberPlaylistTransferState(it, graph) { onPlainCreated() } }
    val count by produceState(0, store, transfer?.changes) { value = withContext(Dispatchers.IO) { store?.playlists()?.size ?: 0 } }

    FilledIconButton(onClick = { choosing = true }, modifier = Modifier.size(36.dp)) {
        Icon(Symbols.Default.Add, stringResource(Res.string.library_playlist_add), Modifier.size(20.dp))
    }
    if (choosing) {
        fun pick(action: () -> Unit) {
            choosing = false
            action()
        }
        SonoraSheet({ choosing = false }, title = stringResource(Res.string.library_playlist_add)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SegmentedList(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    if (adder != null || store != null) {
                        ListTile(stringResource(Res.string.playlist_create_title), icon = Symbols.Default.Add) { pick { creatingPlain = true } }
                    }
                    ListTile(stringResource(Res.string.smart_desc), supporting = stringResource(Res.string.library_playlist_smart_hint), icon = Symbols.Default.AutoAwesome) {
                        pick { creatingSmart = true }
                    }
                    if (import.available) {
                        ListTile(stringResource(Res.string.import_chip), supporting = stringResource(Res.string.library_playlist_import_hint), icon = MenuIcons.Import) {
                            pick { if (import.lists.any { it.createdId == null }) onPlaylistImport() else importing = true }
                        }
                    } else if (transfer?.canImport == true) {
                        ListTile(stringResource(Res.string.playlist_menu_import_device), icon = MenuIcons.Import) { pick(transfer::openImport) }
                    }
                }
                val backs = transfer?.canBackup == true && count > 0
                val restores = transfer?.canRestore == true
                if (transfer != null && (backs || restores)) {
                    SheetSectionLabel(stringResource(Res.string.library_playlists_device))
                    SegmentedList(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                        if (backs) ListTile(stringResource(Res.string.library_playlist_backup), icon = MenuIcons.Backup) { pick(transfer::backup) }
                        if (restores) ListTile(stringResource(Res.string.library_playlist_restore), icon = MenuIcons.Restore) { pick { transfer.openRestore() } }
                    }
                }
            }
        }
    }
    if (creatingPlain && adder != null) {
        NewPlaylistSheet(adder, songs = null, onDismiss = { creatingPlain = false }) { created ->
            if (created is PlaylistTarget.Sonora) onMixedPlaylist(created.id) else onPlainCreated()
        }
    } else if (creatingPlain && store != null) {
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_create_title),
            confirmLabel = stringResource(Res.string.playlist_create_confirm),
            initial = "",
            existingNames = emptyList(),
            onDismiss = { creatingPlain = false },
            onConfirm = { name ->
                store.createPlaylist(name)
                onPlainCreated()
            },
        )
    }
    if (creatingSmart) SmartPlaylistSheet(graph, initial = null, onDismiss = { creatingSmart = false })
    if (importing) {
        PlaylistImportSheets(
            graph,
            onDeviceApps = transfer?.takeIf { it.canImport }?.let { state ->
                {
                    importing = false
                    state.openImport()
                }
            },
            onStarted = {
                importing = false
                onPlaylistImport()
            },
            onDismiss = { importing = false },
        )
    }
    if (transfer != null) PlaylistTransferDialogs(transfer, userPlaylistCount = count)
}
