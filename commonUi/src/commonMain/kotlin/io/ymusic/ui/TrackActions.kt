package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import io.sonora.core.design.MenuEntry
import io.sonora.core.design.TrackActionSlot
import io.sonora.core.design.collectSlots
import io.sonora.core.playback.canonicalTrack
import io.ymusic.mediastore.model.MediaStoreItem
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The features' entries of a library song's menu, as labelled actions; none without a library. */
@Composable
internal fun rememberTrackActions(graph: AppGraph, song: MediaStoreItem): List<MenuEntry> {
    val slots by graph.core.uiExtensions.collectSlots<TrackActionSlot>()
    val track = remember(song) { song.canonicalTrack() }
    if (graph.mediaStore == null || track == null) return emptyList()
    return slots.filter { it.isAvailableFor(track) }.map { slot ->
        MenuEntry(stringResource(slot.label), slot.icon) { graph.processScope.launch { slot.onAction(track) } }
    }
}
