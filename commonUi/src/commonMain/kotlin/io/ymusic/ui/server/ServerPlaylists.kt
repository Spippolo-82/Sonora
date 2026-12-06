package io.ymusic.ui.server

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.ui.DesignColors
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PlaylistNameDialog
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.add_to_playlist_new
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_delete_playlist
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.nd_song_count
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.playlist_delete_title
import io.ymusic.ui.resources.playlist_rename_confirm
import io.ymusic.ui.resources.playlist_rename_title
import io.ymusic.ui.resources.server_playlist_added
import io.ymusic.ui.resources.server_playlist_delete_message
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * The server's playlist edits shared by every page: [open] shows "Add to playlist" for songs, and [version] moves on
 * after each change, so pages showing playlists load them again.
 */
internal class ServerPlaylists(private val logger: Logger?) {
    var pending by mutableStateOf<Pair<MusicServer, List<String>>?>(null)
        private set
    var version by mutableIntStateOf(0)
        private set

    fun open(server: MusicServer, songIds: List<String>) {
        if (songIds.isNotEmpty()) pending = server to songIds
    }

    fun dismiss() {
        pending = null
    }

    fun changed() {
        version++
    }

    /** Runs [edit]; a failure is logged and handed to [onError] as the message to show. */
    suspend fun run(what: String, onError: (Throwable) -> Unit, edit: suspend () -> Unit): Boolean = try {
        edit()
        changed()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger?.log(Logger.Level.WARN, "server playlist $what failed", e)
        onError(e)
        false
    }
}

internal val LocalServerPlaylists = compositionLocalOf<ServerPlaylists?> { null }

/** "Add to playlist" for the [ServerPlaylists.pending] songs: the server's playlists, a new one first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServerAddToPlaylistHost(playlists: ServerPlaylists) {
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val (server, songIds) = playlists.pending ?: return
    var attempt by remember(server) { mutableIntStateOf(0) }
    var result by remember(server) { mutableStateOf<Result<List<ServerPlaylist>>?>(null) }
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(server, attempt) {
        result = null
        result = try {
            Result.success(server.playlists())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val fail: (Throwable) -> Unit = { e -> scope.launch { snackbar(getString(errorText(e))) } }
    val added: (String) -> Unit = { name -> scope.launch { snackbar(getString(Res.string.server_playlist_added, name)) } }
    ModalBottomSheet(
        onDismissRequest = { playlists.dismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                stringResource(Res.string.menu_add_to_playlist),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            SheetRow(Icons.Default.Add, stringResource(Res.string.add_to_playlist_new), null, accent = true) { creating = true }
            val list = result?.getOrNull()
            when {
                result == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                list == null -> Box(Modifier.fillMaxWidth().padding(16.dp)) {
                    TextButton(onClick = { attempt++ }) { Text(stringResource(Res.string.nd_retry)) }
                }
                else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(list, key = { it.id }) { playlist ->
                        SheetRow(Icons.AutoMirrored.Outlined.QueueMusic, playlist.name, stringResource(Res.string.nd_song_count, playlist.songCount)) {
                            playlists.dismiss()
                            scope.launch {
                                if (playlists.run("add", fail) { server.addToPlaylist(playlist.id, songIds) }) added(playlist.name)
                            }
                        }
                    }
                }
            }
        }
    }
    if (creating) {
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_create_title),
            confirmLabel = stringResource(Res.string.playlist_create_confirm),
            initial = "",
            existingNames = result?.getOrNull().orEmpty().map { it.name },
            onDismiss = { creating = false },
            onConfirm = { name ->
                if (playlists.run("create", fail) { server.createPlaylist(name, songIds) }) {
                    playlists.dismiss()
                    added(name)
                }
            },
        )
    }
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, subtitle: String?, accent: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (accent) DesignColors.Accent else DesignColors.InkSoft)
        Column(Modifier.weight(1f)) {
            Text(title, color = if (accent) DesignColors.Accent else DesignColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = DesignColors.InkFaint) }
        }
    }
}

/** A new server playlist from its name; [onCreated] opens it. */
@Composable
internal fun ServerNewPlaylistDialog(server: MusicServer, existing: List<String>, onDismiss: () -> Unit, onCreated: (ServerPlaylist) -> Unit) {
    val playlists = LocalServerPlaylists.current ?: return
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    PlaylistNameDialog(
        title = stringResource(Res.string.playlist_create_title),
        confirmLabel = stringResource(Res.string.playlist_create_confirm),
        initial = "",
        existingNames = existing,
        onDismiss = onDismiss,
        onConfirm = { name ->
            var created: ServerPlaylist? = null
            playlists.run("create", { e -> scope.launch { snackbar(getString(errorText(e))) } }) { created = server.createPlaylist(name) }
            created?.let(onCreated)
        },
    )
}

/** Rename for a server playlist; [onRenamed] gets the new name. */
@Composable
internal fun ServerRenamePlaylistDialog(server: MusicServer, playlist: ServerPlaylist, onDismiss: () -> Unit, onRenamed: (String) -> Unit) {
    val playlists = LocalServerPlaylists.current ?: return
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    PlaylistNameDialog(
        title = stringResource(Res.string.playlist_rename_title),
        confirmLabel = stringResource(Res.string.playlist_rename_confirm),
        initial = playlist.name,
        existingNames = emptyList(),
        onDismiss = onDismiss,
        onConfirm = { name ->
            if (playlists.run("rename", { e -> scope.launch { snackbar(getString(errorText(e))) } }) { server.renamePlaylist(playlist.id, name) }) onRenamed(name)
        },
    )
}

/** The delete confirmation for a server playlist, as a sheet; [onDeleted] leaves its page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServerDeletePlaylistSheet(server: MusicServer, playlist: ServerPlaylist, onDismiss: () -> Unit, onDeleted: () -> Unit) {
    val playlists = LocalServerPlaylists.current ?: return
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DesignColors.Surface) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.playlist_delete_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(Res.string.server_playlist_delete_message, playlist.name), color = DesignColors.InkSoft)
            Button(onClick = {
                scope.launch {
                    val deleted = playlists.run("delete", { e -> scope.launch { snackbar(getString(errorText(e))) } }) { server.deletePlaylist(playlist.id) }
                    onDismiss()
                    if (deleted) onDeleted()
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.menu_delete_playlist)) }
        }
    }
}
