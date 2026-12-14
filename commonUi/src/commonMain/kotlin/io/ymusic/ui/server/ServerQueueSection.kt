package io.ymusic.ui.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.HandoffIcons
import io.sonora.core.design.HandoffTiles
import io.sonora.core.spi.server.ServerPlayQueue
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.connect_send
import io.ymusic.ui.resources.connect_server_queue
import io.ymusic.ui.resources.connect_server_queue_by
import io.ymusic.ui.resources.connect_server_queue_hint
import io.ymusic.ui.resources.connect_server_queue_save
import io.ymusic.ui.resources.connect_take
import io.ymusic.ui.resources.error_generic
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val SERVER_QUEUE_FAILED = "E93002"

/** On the Connect page, the queue the music server keeps: saved as it plays, picked up by any of the user's devices. */
@Composable
internal fun ServerQueueSection(graph: AppGraph) {
    val sync = graph.playback.serverQueue
    val server by sync.server.collectAsState()
    val current = server?.takeIf { it.keepsPlayQueue } ?: return
    val enabled by sync.enabled.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var saved by remember(current) { mutableStateOf<ServerPlayQueue?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(current, reload) {
        saved = try {
            sync.saved()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("server-queue")?.log(Logger.Level.INFO, "reading the server's play queue failed", e)
            null
        }
    }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.connect_server_queue), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.connect_server_queue_save, current.account.kind.label), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(Res.string.connect_server_queue_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = enabled, onCheckedChange = { on -> scope.launch { sync.setEnabled(on) } })
        }
        saved?.let { queue ->
            val song = queue.songs.firstOrNull { it.id == queue.currentId } ?: queue.songs.first()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        listOfNotNull(song.artist, queue.changedBy?.let { stringResource(Res.string.connect_server_queue_by, it) }).joinToString(" · "),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HandoffTiles(
                    HandoffIcons(Symbols.Outlined.PhoneAndroid, Symbols.Outlined.CloudQueue, Symbols.Default.ChevronRight),
                    sendLabel = stringResource(Res.string.connect_send),
                    takeLabel = stringResource(Res.string.connect_take),
                    onSend = null,
                    onTake = {
                        scope.launch {
                            try {
                                sync.resume()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                graph.logger?.fork("server-queue")?.log(Logger.Level.WARN, "resuming the server's play queue failed", e)
                                snackbar(getString(Res.string.error_generic, SERVER_QUEUE_FAILED))
                            } finally {
                                reload++
                            }
                        }
                    },
                )
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}
