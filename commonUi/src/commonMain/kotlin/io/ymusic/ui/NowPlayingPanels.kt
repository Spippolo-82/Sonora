package io.ymusic.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.sonora.core.design.NowPlayingActionSlot
import io.sonora.core.design.NowPlayingLineSlot
import io.sonora.core.design.NowPlayingPanel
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

internal const val LYRICS_PANEL = "lyrics"
