package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val lyrics = rememberNowPlayingPanel(coordinator.graph, LYRICS_PANEL)
    Column(modifier.width(340.dp).fillMaxHeight().background(DesignColors.Surface)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PanelTab(Res.string.side_panel_queue, panel == SidePanel.Queue) { onSelect(SidePanel.Queue) }
            if (lyrics != null) PanelTab(Res.string.lyrics_title, panel == SidePanel.Lyrics) { onSelect(SidePanel.Lyrics) }
            Spacer(Modifier.weight(1f))
            ActionIcon(Symbols.Outlined.Close, stringResource(Res.string.cd_close), iconSize = 20.dp, hitSize = 36.dp) { onSelect(SidePanel.Off) }
        }
        if (panel == SidePanel.Lyrics && lyrics != null) {
            lyrics.Content(showTitle = false, Modifier.weight(1f).fillMaxWidth())
        } else {
            QueuePane(coordinator, largeRows = false, focusCurrent = false, modes = false)
        }
    }
}

@Composable
private fun PanelTab(label: StringResource, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else DesignColors.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            stringResource(label),
            style = TextStyle(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else DesignColors.InkSecondary,
            ),
        )
    }
}

/** The player bar's switches for the side panel: queue and lyrics, each closing it again. */
@Composable
internal fun SidePanelToggles(graph: AppGraph, iconSize: Dp) {
    val settings = graph.settings
    val panel = sidePanelOf(settings)
    val lyrics = rememberNowPlayingPanel(graph, LYRICS_PANEL)
    val scope = rememberCoroutineScope()
    fun toggle(target: SidePanel) {
        scope.launch { settings.setSidePanel(if (panel == target) SidePanel.Off else target) }
    }
    if (lyrics != null) {
        ActionIcon(
            Symbols.Outlined.Lyrics,
            stringResource(Res.string.lyrics_title),
            iconSize = iconSize,
            tint = if (panel == SidePanel.Lyrics) DesignColors.Accent else DesignColors.InkMuted,
        ) { toggle(SidePanel.Lyrics) }
    }
    ActionIcon(
        Symbols.AutoMirrored.Outlined.QueueMusic,
        stringResource(Res.string.side_panel_queue),
        iconSize = iconSize,
        tint = if (panel == SidePanel.Queue) DesignColors.Accent else DesignColors.InkMuted,
    ) { toggle(SidePanel.Queue) }
}
