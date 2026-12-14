package io.ymusic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ConnectPlacement
import io.sonora.core.design.ConnectSectionSlot
import io.sonora.core.design.UiExtensionRegistry
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.connect_sync_history
import io.ymusic.ui.resources.connect_sync_history_hint
import io.ymusic.ui.rooms.RoomsSection
import io.ymusic.ui.server.ServerQueueSection
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val OWNER = "app"

/** The app's own parts of the Connect page: history sync, listening rooms and the music server's queue. */
internal fun UiExtensionRegistry.registerConnectSections(graph: AppGraph) {
    register(AppConnectSection("history-sync", ConnectPlacement.Settings, 0) { HistorySyncRow(graph) })
    register(AppConnectSection("rooms", ConnectPlacement.Section, 0) { RoomsSection(graph) })
    register(AppConnectSection("server-queue", ConnectPlacement.Section, 1) { ServerQueueSection(graph) })
}

private class AppConnectSection(
    override val id: String,
    override val placement: ConnectPlacement,
    override val order: Int,
    private val content: @Composable () -> Unit,
) : ConnectSectionSlot {
    override val ownerId: String = OWNER

    @Composable
    override fun Content() = content()
}

@Composable
private fun HistorySyncRow(graph: AppGraph) {
    val sync = graph.historySync ?: return
    val syncing by sync.enabled.collectAsState()
    val scope = rememberCoroutineScope()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.connect_sync_history), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(Res.string.connect_sync_history_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = syncing, onCheckedChange = { on -> scope.launch { sync.setEnabled(on) } })
    }
}
