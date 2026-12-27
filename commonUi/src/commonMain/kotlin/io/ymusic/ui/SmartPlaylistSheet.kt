package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.ui.sources.sourceIcon
import io.ymusic.mediastore.model.MediaStoreItem
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import io.ymusic.ui.server.errorText as serverErrorText

/**
 * [SmartPlaylistEditor] over every source of the app: saves a Sonora smart playlist to the settings, or a new one over a
 * single server that keeps smart playlists itself to that server. [library] is the device's songs when the caller has
 * them already; [onSaved] gets the Sonora playlist saved.
 */
@Composable
internal fun SmartPlaylistSheet(
    graph: AppGraph,
    initial: SmartPlaylist?,
    onDismiss: () -> Unit,
    library: List<MediaStoreItem>? = null,
    onSaved: (SmartPlaylist) -> Unit = {},
) {
    val snackbar = LocalSnackbar.current
    val log = remember(graph) { graph.logger?.fork("smart-playlist") }
    var deviceSongs by remember { mutableStateOf(library.orEmpty()) }
    var stats by remember { mutableStateOf(SmartStats.None) }
    LaunchedEffect(graph, library) {
        if (library == null) deviceSongs = graph.mediaStore?.allItems().orEmpty()
        stats = SmartStats.load(graph)
    }
    val accounts by remember(graph) { graph.servers.accountsFlow() }.collectAsStateWithLifecycle(emptyList())
    val device = if (graph.mediaStore != null) listOf(SmartSourceOption(SmartPlaylist.DEVICE, stringResource(AppSource.Local.label), AppSource.Local.icon)) else emptyList()
    val sources = device +
        accounts.map { SmartSourceOption(it.id, sourceTitle(AppSource.Server, it, accounts), it.kind.icon) } +
        SmartSourceOption(SmartPlaylist.YOUTUBE, stringResource(AppSource.YouTube.label), AppSource.YouTube.icon) +
        graph.core.sources.otherLibraries().map { SmartSourceOption(smartKeyOf(it), it.displayName, graph.core.uiExtensions.sourceIcon(it.sourceType)) }
    SmartPlaylistEditor(
        initial = initial,
        library = deviceSongs,
        stats = stats,
        evaluator = graph.smartPlaylists,
        sources = sources,
        loadSource = { key -> smartEditorSourceSongs(graph, key, log) { snackbar(it) } },
        onDismiss = onDismiss,
        onSave = { saved ->
            onDismiss()
            graph.processScope.launch { graph.smartPlaylists.save(saved) }
            onSaved(saved)
        },
        log = log,
        unknownTo = graph.core.sources::smartUnknown,
        native = { key -> graph.serverRefs.server(key)?.smartPlaylists },
        onSaveNative = { accountId, name, rules ->
            onDismiss()
            val smart = graph.serverRefs.server(accountId)?.smartPlaylists ?: return@SmartPlaylistEditor
            graph.processScope.launch {
                try {
                    smart.save(null, name, rules.toJson())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.fork("server-save")?.log(Logger.Level.WARN, "a server smart playlist could not be saved", e)
                    snackbar(serverErrorText(e).load())
                }
            }
        },
    )
}
