package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.core.spi.playlists.SmartSort
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.mediastore.model.Playlist
import io.ymusic.mediastore.model.PlaylistItemDetail
import io.ymusic.ui.AppGraph
import io.ymusic.ui.SmartStats
import io.ymusic.ui.hasArtSource
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.playhistory.PlayHistoryStore
import io.ymusic.ui.playhistory.mediaItemsByPlayHistoryCodes
import io.ymusic.ui.smartDeviceSongs
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlin.time.Clock

/** What the Playlists tab has loaded: the user playlists with their art, and the opened playlist's songs. */
@Stable
internal class PlaylistLoads {
    var userLists by mutableStateOf<List<Pair<Playlist, Int>>?>(null)

    /** Each user playlist's thumbnail: the art of its most recently added song that has artwork. */
    var userArt by mutableStateOf<Map<Long, String?>>(emptyMap())

    /** A system playlist's songs (intrinsic order, no sort). */
    var systemSongs by mutableStateOf<List<MediaStoreItem>?>(null)

    /** A user playlist's ordered membership, kept as PlaylistItemDetail so it can be sorted by addedAt as well as by title. */
    var userItems by mutableStateOf<List<PlaylistItemDetail>?>(null)

    /** Create/rename/delete don't emit itemsChanges, so the outer content tick won't reload the list —
     *  bump this after any playlist mutation to reload playlists() + counts. */
    var refreshTick by mutableStateOf(0)
}

@Composable
internal fun rememberPlaylistLoads(
    store: BetterMediaStore,
    graph: AppGraph,
    content: LibraryContent,
    openId: Long?,
    playHistory: PlayHistoryStore?,
    openRule: SmartPlaylist?,
): PlaylistLoads {
    val loads = remember { PlaylistLoads() }
    LaunchedEffect(content, loads.refreshTick) {
        val loaded = store.playlists().map { it to store.playlistItemDetails(it.id) }
        loads.userArt = loaded.associate { (playlist, details) ->
            playlist.id to details.sortedByDescending { it.addedAt }.firstOrNull { hasArtSource(it.mediaItem) }?.let { localArtUrl(it.mediaItem) }
        }
        loads.userLists = loaded.map { (playlist, details) -> playlist to details.size }
    }
    // The opened playlist's songs. System lists are one-shot queries (re-run when the library changes);
    // a user playlist reads its live membership so add/remove/reorder reflect at once. We DON'T clear
    // the previous list first — it stays until the new one lands (Folders-style), so drilling in
    // doesn't flash empty then reflow.
    LaunchedEffect(openId, content, playHistory, openRule) {
        val id = openId ?: return@LaunchedEffect
        if (id <= SmartPlaylist.FIRST_ID) {
            val rule = openRule
            val history = playHistory
            fun evaluate(stats: SmartStats) = rule?.let { graph.smartDeviceSongs(it, content.songs, stats, Clock.System.now().toEpochMilliseconds()) }.orEmpty()
            when {
                rule == null -> loads.systemSongs = emptyList()
                history == null -> loads.systemSongs = evaluate(SmartStats.None)
                // A random order is drawn once: following every play would reshuffle the list under the listener.
                rule.sort == SmartSort.Random -> loads.systemSongs = evaluate(SmartStats.load(graph))
                else -> history.changes.onStart { emit(Unit) }.collect { loads.systemSongs = evaluate(SmartStats.load(graph)) }
            }
            return@LaunchedEffect
        }
        if (id > 0) {
            // Item changes too: a member queued by video id resolves (appears) once its download lands.
            merge(store.playlistChanges(id).map { }, store.itemsChanges()).collect { loads.userItems = store.playlistItemDetails(id) }
            return@LaunchedEffect
        }
        if (id == SMART_RANDOM_MIX) {
            loads.systemSongs = content.songs.shuffled().take(RANDOM_MIX_SIZE)
            return@LaunchedEffect
        }
        val history = playHistory
        if (history == null) {
            loads.systemSongs = emptyList()
            return@LaunchedEffect
        }
        history.changes.onStart { emit(Unit) }.collect {
            val codes = when (id) {
                SMART_RECENT_PLAY -> history.localRecent()
                SMART_TOP_TRACKS -> history.localTopChart()
                SMART_REDISCOVER -> history.localRediscover()
                else -> emptyList()
            }
            loads.systemSongs = mediaItemsByPlayHistoryCodes(content.songs, codes)
        }
    }
    return loads
}
