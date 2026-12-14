package io.sonora.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.mediastore.model.Playlist
import io.ymusic.ui.AppTextField
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DialogSecondaryButton
import io.ymusic.ui.ElevatedBarDialog
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.errorMessage
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.add_to_playlist_new
import io.ymusic.ui.resources.cd_add_to_playlist
import io.ymusic.ui.resources.delete_from_disk_confirm
import io.ymusic.ui.resources.delete_from_disk_message
import io.ymusic.ui.resources.delete_from_disk_title
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.playlist_delete_message
import io.ymusic.ui.resources.playlist_delete_title
import io.ymusic.ui.resources.playlist_name_exists
import io.ymusic.ui.resources.playlist_name_hint
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** The irreversible-delete gate: names the file, says it cannot be undone, and runs [delete] only
 *  on explicit confirm. A failed delete keeps the dialog open with the error (the row stays — the
 *  store is only touched after the file is gone). */
@Composable
internal fun DeleteFromDiskDialog(
    item: MediaStoreItem,
    onDismiss: () -> Unit,
    log: Logger?,
    delete: suspend () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember(item) { mutableStateOf(false) }
    var errorCode by remember(item) { mutableStateOf<String?>(null) }
    val dismiss = { if (!busy) onDismiss() }
    ElevatedBarDialog(
        title = stringResource(Res.string.delete_from_disk_title),
        onDismiss = dismiss,
        canScrollBackward = false,
        canScrollForward = false,
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.dialog_cancel), enabled = !busy, onClick = dismiss)
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    errorCode = null
                    scope.launch {
                        try {
                            delete()
                            onDismiss()
                        } catch (c: kotlinx.coroutines.CancellationException) {
                            throw c
                        } catch (t: Throwable) {
                            val code = t.errorCode()
                            if (code == null) {
                                log?.captureError(t, "delete from disk failed")
                            } else {
                                log?.log(Logger.Level.WARN, "delete from disk failed", t)
                            }
                            errorCode = code ?: "E50008"
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(stringResource(Res.string.delete_from_disk_confirm), color = MaterialTheme.colorScheme.error) }
        },
    ) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            Text(
                stringResource(Res.string.delete_from_disk_message, item.title),
                style = TextStyle(fontSize = 14.sp, color = DesignColors.Ink),
            )
            errorCode?.let {
                Text(
                    errorMessage(it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** Create / rename text-input dialog, in the app's standard [ElevatedBarDialog] chrome. [onConfirm]
 *  runs the store mutation; the dialog closes after it (or on cancel). Confirm is disabled while the
 *  field is blank or the mutation is running. */
@Composable
internal fun PlaylistNameDialog(
    title: String,
    confirmLabel: String,
    initial: String,
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onConfirm: suspend (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    val trimmed = name.trim()
    val duplicate = trimmed.isNotEmpty() && existingNames.any { it.equals(trimmed, ignoreCase = true) }
    val canSubmit = !busy && trimmed.isNotEmpty() && !duplicate
    val dismiss = { if (!busy) onDismiss() }
    val submit = {
        if (canSubmit) {
            busy = true
            scope.launch {
                try {
                    onConfirm(trimmed)
                    onDismiss()
                } finally {
                    busy = false
                }
            }
        }
        Unit
    }
    ElevatedBarDialog(
        title = title,
        onDismiss = dismiss,
        canScrollBackward = false,
        canScrollForward = false,
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.dialog_cancel), enabled = !busy, onClick = dismiss)
            TextButton(enabled = canSubmit, onClick = submit) { Text(confirmLabel, color = DesignColors.Accent) }
        },
    ) {
        AppTextField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(Res.string.playlist_name_hint),
            autoFocus = true,
            isError = duplicate,
            supportingText = if (duplicate) stringResource(Res.string.playlist_name_exists) else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}

/** Delete-playlist confirm, in the standard [ElevatedBarDialog] chrome. Removes the playlist (its
 *  membership cascades); the songs stay in the library. */
@Composable
internal fun DeletePlaylistDialog(name: String, onDismiss: () -> Unit, delete: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val dismiss = { if (!busy) onDismiss() }
    ElevatedBarDialog(
        title = stringResource(Res.string.playlist_delete_title),
        onDismiss = dismiss,
        canScrollBackward = false,
        canScrollForward = false,
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.dialog_cancel), enabled = !busy, onClick = dismiss)
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            delete()
                            onDismiss()
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(stringResource(Res.string.delete_from_disk_confirm), color = MaterialTheme.colorScheme.error) }
        },
    ) {
        Text(
            stringResource(Res.string.playlist_delete_message, name),
            style = TextStyle(fontSize = 14.sp, color = DesignColors.Ink),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        )
    }
}

/** The "Add to playlist" picker, in the standard [ElevatedBarDialog] chrome: the user's playlists
 *  plus a "New playlist…" row. Picking a playlist appends [songs] and closes; "New playlist…" swaps to
 *  the name dialog, then creates + appends. [onAdded] runs once they are in a playlist. */
@Composable
internal fun AddToPlaylistDialog(
    store: BetterMediaStore,
    songs: List<MediaStoreItem>,
    onDismiss: () -> Unit,
    onAdded: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var lists by remember { mutableStateOf<List<Playlist>?>(null) }
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { lists = store.playlists() }

    if (creating) {
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_create_title),
            confirmLabel = stringResource(Res.string.playlist_create_confirm),
            initial = "",
            existingNames = lists.orEmpty().map { it.name },
            onDismiss = onDismiss,
            onConfirm = { name ->
                val pl = store.createPlaylist(name)
                store.addToPlaylist(pl.id, songs)
                onAdded()
            },
        )
        return
    }

    val listState = rememberLazyListState()
    ElevatedBarDialog(
        title = stringResource(Res.string.cd_add_to_playlist),
        onDismiss = onDismiss,
        canScrollBackward = listState.canScrollBackward,
        canScrollForward = listState.canScrollForward,
        buttons = { DialogSecondaryButton(stringResource(Res.string.dialog_cancel), onClick = onDismiss) },
    ) {
        val loaded = lists
        if (loaded == null) {
            Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                PageLoadingIndicator(Modifier.size(40.dp))
            }
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                item("new") {
                    PlaylistPickRow(Symbols.Default.Add, stringResource(Res.string.add_to_playlist_new), DesignColors.Accent) { creating = true }
                }
                items(loaded, key = { it.id }) { pl ->
                    PlaylistPickRow(Symbols.AutoMirrored.Filled.PlaylistPlay, pl.name, DesignColors.Ink) {
                        scope.launch {
                            store.addToPlaylist(pl.id, songs)
                            onAdded()
                            onDismiss()
                        }
                    }
                }
            }
        }
    }
}

/** A full-bleed picker row matching the region dialog's rows (24/12 inset, 14sp). */
@Composable
internal fun PlaylistPickRow(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = color)
        Text(label, style = TextStyle(fontSize = 14.sp, color = color), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Saves the opened playlist as [id, name] (empty = none open). */
internal val OpenPlaylistSaver = listSaver<Pair<Long, String>?, Any>(
    save = { open -> open?.let { listOf(it.first, it.second) } ?: emptyList() },
    restore = { flat -> if (flat.isEmpty()) null else flat[0] as Long to flat[1] as String },
)

// ---- shared pieces ----
