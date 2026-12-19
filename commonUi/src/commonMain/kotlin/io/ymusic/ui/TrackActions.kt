package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import io.sonora.core.design.MenuEntry
import io.sonora.core.design.TrackActionSlot
import io.sonora.core.design.collectSlots
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.playback.canonicalTrack
import io.sonora.core.playback.mediaUri
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The features' entries of a library song's menu, as labelled actions; none without a library. */
@Composable
internal fun rememberTrackActions(graph: AppGraph, song: MediaStoreItem, shown: List<MenuEntry> = emptyList()): List<MenuEntry> {
    val track = remember(song) { song.canonicalTrack() }
    return rememberTrackActions(graph, track.takeIf { graph.mediaStore != null }, shown)
}

/** The features' entries of [item]'s menu, any source; [server] tells the music server's songs from other streams. */
@Composable
internal fun rememberTrackActions(
    graph: AppGraph,
    item: PlayableItem?,
    server: io.sonora.core.spi.server.MusicServer?,
    shown: List<MenuEntry> = emptyList(),
): List<MenuEntry> {
    val podcasts by remember(graph) { graph.core.features.observe<io.sonora.core.spi.PodcastFeature>() }.collectAsState(null)
    val track = remember(item, server, podcasts) {
        item?.let { playable ->
            val episode = playable is PlayableItem.LocalMedia && podcasts?.isEpisode(playable.uri) == true
            playable.mediaUri(server)?.let { playable.canonicalTrack(it, episode) }
        }
    }
    return rememberTrackActions(graph, track, shown)
}

/**
 * The entries the features add to [track]'s menu, each only where the feature takes the track ([TrackActionSlot.isAvailableFor]);
 * an entry labelled like one of [shown] is left out, so a menu never lists the same action twice.
 */
@Composable
internal fun rememberTrackActions(graph: AppGraph, track: CanonicalTrack?, shown: List<MenuEntry> = emptyList()): List<MenuEntry> =
    rememberTrackActionMaker(graph)(track, shown)

/** [rememberTrackActions] for menus built outside the composition, one item at a time. */
@Composable
internal fun rememberTrackActionMaker(graph: AppGraph): (CanonicalTrack?, List<MenuEntry>) -> List<MenuEntry> {
    val labelled = LocalTrackActionSlots.current ?: labelledTrackActions(graph)
    return { track, shown ->
        if (track == null) {
            emptyList()
        } else {
            val taken = shown.mapTo(HashSet()) { it.label }
            labelled.filter { (slot, label) -> label !in taken && slot.isAvailableFor(track) }.map { (slot, label) ->
                MenuEntry(label, slot.icon) { graph.processScope.launch { slot.onAction(track) } }
            }
        }
    }
}

/** The features' track actions with their labels, collected once for the screens under the app's root; null outside it. */
internal val LocalTrackActionSlots = compositionLocalOf<List<Pair<TrackActionSlot, String>>?> { null }

@Composable
internal fun labelledTrackActions(graph: AppGraph): List<Pair<TrackActionSlot, String>> {
    val slots by graph.core.uiExtensions.collectSlots<TrackActionSlot>()
    return slots.map { it to stringResource(it.label) }
}
