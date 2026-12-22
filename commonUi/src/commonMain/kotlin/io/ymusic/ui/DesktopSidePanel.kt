package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.nowplaying.QueuePane
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.resources.lyrics_title
import io.ymusic.ui.resources.side_panel_queue
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the desktop window shows beside the content, while something plays. */
internal enum class SidePanel(val wire: String) {
    Off("off"),
    Queue("queue"),
    Lyrics("lyrics"),
    ;

    companion object {
        fun of(wire: String) = entries.firstOrNull { it.wire == wire } ?: Queue
    }
}

private const val SIDE_PANEL_KEY = "desktop.sidePanel"

@Composable
internal fun sidePanelOf(settings: SettingsStore): SidePanel =
    SidePanel.of(settings.string(SIDE_PANEL_KEY, SidePanel.Queue.wire).collectAsStateWithLifecycle().value)

internal suspend fun SettingsStore.setSidePanel(panel: SidePanel) = putString(SIDE_PANEL_KEY, panel.wire)

/** Windows narrower than this keep the whole width for the content. */
internal val SidePanelFrom = 1000.dp

/** Touch windows from this wide (a tablet held wide, an open foldable) put the panel beside the content too. */
internal val TouchSidePanelFrom = 900.dp

/** The queue or the synced lyrics, beside the content as in a desktop music player. */
@Composable
internal fun DesktopSidePanel(coordinator: PlaybackCoordinator, panel: SidePanel, onSelect: (SidePanel) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.width(340.dp).fillMaxHeight().background(DesignColors.Surface)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SidePanelTabs(coordinator.graph, panel, Modifier.weight(1f), onSelect)
            ActionIcon(Symbols.Outlined.Close, stringResource(Res.string.cd_close), iconSize = 20.dp, hitSize = 36.dp) { onSelect(SidePanel.Off) }
        }
        SidePanelContent(coordinator, panel)
    }
}

/** Queue and Lyrics as one connected choice; nothing to choose where no lyrics are installed. */
@Composable
internal fun SidePanelTabs(graph: AppGraph, panel: SidePanel, modifier: Modifier = Modifier, onSelect: (SidePanel) -> Unit) {
    if (rememberNowPlayingPanel(graph, LYRICS_PANEL) == null) return Spacer(modifier)
    ConnectedChoice(
        listOf(SidePanel.Queue, SidePanel.Lyrics),
        panel,
        { stringResource(it.label) },
        modifier,
        PaddingValues(horizontal = 12.dp),
        icon = { it.icon },
        onSelect = onSelect,
    )
}

/** What [panel] shows, filling the rest of the column. */
@Composable
internal fun ColumnScope.SidePanelContent(coordinator: PlaybackCoordinator, panel: SidePanel) {
    val lyrics = rememberNowPlayingPanel(coordinator.graph, LYRICS_PANEL)
    if (panel == SidePanel.Lyrics && lyrics != null) {
        lyrics.Content(showTitle = false, Modifier.weight(1f).fillMaxWidth())
    } else {
        QueuePane(coordinator, largeRows = false, focusCurrent = false, modes = false)
    }
}

/** The player bar's switches for the side panel, connected: queue and lyrics, each closing it again. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SidePanelToggles(graph: AppGraph) {
    val settings = graph.settings
    val panel = sidePanelOf(settings)
    val scope = rememberCoroutineScope()
    val lyrics = rememberNowPlayingPanel(graph, LYRICS_PANEL) != null
    val leading = ButtonGroupDefaults.connectedLeadingButtonShapes().shape
    val trailing = ButtonGroupDefaults.connectedTrailingButtonShapes().shape
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        listOfNotNull(SidePanel.Queue, SidePanel.Lyrics.takeIf { lyrics }).forEachIndexed { index, target ->
            val on = panel == target
            val label = stringResource(target.label)
            PointerTooltip(label) {
                FilledTonalIconToggleButton(
                    checked = on,
                    onCheckedChange = { scope.launch { settings.setSidePanel(if (on) SidePanel.Off else target) } },
                    modifier = Modifier.size(44.dp, 40.dp),
                    shape = if (on || !lyrics) CircleShape else if (index == 0) leading else trailing,
                    colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(target.icon, label, Modifier.size(20.dp))
                }
            }
        }
    }
}

private val SidePanel.label: StringResource
    get() = if (this == SidePanel.Lyrics) Res.string.lyrics_title else Res.string.side_panel_queue

private val SidePanel.icon: ImageVector
    get() = if (this == SidePanel.Lyrics) Symbols.Outlined.Lyrics else Symbols.AutoMirrored.Outlined.QueueMusic
