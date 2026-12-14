package io.sonora.feature.playlists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.playlists.MixedPlaylist
import io.sonora.core.spi.playlists.MixedPlaylists
import io.sonora.feature.playlists.resources.Res
import io.sonora.feature.playlists.resources.add_to_playlist_new
import io.sonora.feature.playlists.resources.dialog_cancel
import io.sonora.feature.playlists.resources.menu_add_to_mixed
import io.sonora.feature.playlists.resources.mixed_playlist_added
import io.sonora.feature.playlists.resources.playlist_create_confirm
import io.sonora.feature.playlists.resources.playlist_create_title
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental

/** Adds the songs [load] gives to a mixed playlist the user picks, or to a new one. */
@Composable
internal fun AddToMixedDialog(store: MixedPlaylists, logger: Logger?, load: suspend () -> List<JsonObject>, onDismiss: () -> Unit) {
    val widgets = SonoraTheme.widgets
    val colors = SonoraTheme.colors
    val log = remember(logger) { logger?.fork("mixed-playlist") }
    val scope = rememberCoroutineScope()
    val snackbar = widgets.rememberSnackbar()
    var lists by remember { mutableStateOf<List<MixedPlaylist>?>(null) }
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(store) {
        lists = try {
            store.playlists()
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            log?.captureUnlessEnvironmental(TechnicalException("E60079", "mixed playlists failed to list for adding a song", cause = e))
            snackbar(widgets.errorMessage("E60079"))
            onDismiss()
            return@LaunchedEffect
        }
    }

    suspend fun add(name: String, into: Long?) {
        try {
            val entries = load()
            if (into == null) store.create(name, entries) else store.append(into, entries)
            snackbar(getString(Res.string.mixed_playlist_added, name))
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            log?.captureError(TechnicalException("E60080", "songs failed to join a mixed playlist", cause = e))
            snackbar(widgets.errorMessage("E60080"))
        }
    }

    if (creating) {
        widgets.NameDialog(
            title = stringResource(Res.string.playlist_create_title),
            confirmLabel = stringResource(Res.string.playlist_create_confirm),
            initial = "",
            existingNames = lists.orEmpty().map { it.name },
            onDismiss = onDismiss,
            onConfirm = { name -> add(name, null) },
        )
        return
    }
    val listState = rememberLazyListState()
    widgets.BarDialog(
        title = stringResource(Res.string.menu_add_to_mixed),
        onDismiss = onDismiss,
        canScrollBackward = listState.canScrollBackward,
        canScrollForward = listState.canScrollForward,
        buttons = { widgets.SecondaryButton(stringResource(Res.string.dialog_cancel), enabled = true, onClick = onDismiss) },
    ) {
        val loaded = lists
        if (loaded == null) {
            Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                widgets.LoadingIndicator(Modifier.size(40.dp))
            }
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                item("new") {
                    PickRow(AddIcon, stringResource(Res.string.add_to_playlist_new), colors.accent) { creating = true }
                }
                items(loaded, key = { it.id }) { playlist ->
                    PickRow(PlaylistPlayIcon, playlist.name, colors.ink) {
                        scope.launch {
                            add(playlist.name, playlist.id)
                            onDismiss()
                        }
                    }
                }
            }
        }
    }
}

/** A full-bleed picker row, as the app's other playlist pickers draw theirs. */
@Composable
private fun PickRow(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = color)
        Text(label, style = TextStyle(fontSize = 14.sp, color = color), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
