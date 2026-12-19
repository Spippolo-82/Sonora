package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import io.sonora.core.design.ConnectPlacement
import io.sonora.core.design.ConnectSectionSlot
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.ui.widgets.ToggleTile
import io.ymusic.ui.icons.Symbols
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
    ToggleTile(
        stringResource(Res.string.connect_sync_history),
        syncing,
        { on -> scope.launch { sync.setEnabled(on) } },
        supporting = stringResource(Res.string.connect_sync_history_hint),
        icon = Symbols.Outlined.History,
    )
}
