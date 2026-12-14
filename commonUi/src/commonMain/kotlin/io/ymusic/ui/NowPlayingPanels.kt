package io.ymusic.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import io.sonora.core.design.NowPlayingActionSlot
import io.sonora.core.design.NowPlayingLineSlot
import io.sonora.core.design.NowPlayingPanel
import io.sonora.core.design.NowPlayingToggle
import io.sonora.core.design.collectSlots

/** The panel of the feature's Now Playing button [id] ("lyrics"); null while no feature offers it. */
@Composable
internal fun rememberNowPlayingPanel(graph: AppGraph, id: String): NowPlayingPanel? {
    val slots by graph.core.uiExtensions.collectSlots<NowPlayingActionSlot>()
    return slots.firstOrNull { it.id == id }?.panel
}

/** A Now Playing panel in a sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NowPlayingPanelSheet(panel: NowPlayingPanel, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        panel.Content(showTitle = true, Modifier.fillMaxWidth().fillMaxHeight(0.85f).navigationBarsPadding())
    }
}

/** The features' lines under Now Playing's artwork. */
@Composable
internal fun NowPlayingLines(graph: AppGraph, modifier: Modifier) {
    val lines by graph.core.uiExtensions.collectSlots<NowPlayingLineSlot>()
    lines.forEach { it.Content(modifier) }
}

/** Each feature's on/off button for what plays, drawn by [content]; a button with nothing to turn is left out. */
@Composable
internal fun NowPlayingToggles(graph: AppGraph, content: @Composable (NowPlayingActionSlot, NowPlayingToggle) -> Unit) {
    val slots by graph.core.uiExtensions.collectSlots<NowPlayingActionSlot>()
    slots.forEach { slot ->
        val toggle = slot.toggle ?: return@forEach
        key(slot.id) { toggle()?.let { content(slot, it) } }
    }
}

/** [NowPlayingToggles] as icons in a row of player actions, accent while on. */
@Composable
internal fun NowPlayingToggleIcons(graph: AppGraph, offTint: Color, iconSize: Dp, hitSize: Dp) {
    NowPlayingToggles(graph) { slot, toggle ->
        ActionIcon(
            slot.icon,
            toggle.description,
            iconSize = iconSize,
            hitSize = hitSize,
            tint = if (toggle.on) DesignColors.Accent else offTint,
            onClick = toggle.onToggle,
        )
    }
}

internal const val LYRICS_PANEL = "lyrics"
