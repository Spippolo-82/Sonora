package io.ymusic.ui

import io.sonora.core.playback.CollectedSong
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.core.spi.playlists.SmartSong
import io.ymusic.mediastore.model.MediaStoreItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** A song a smart playlist's rules read, from this device's library or any other source. */
internal sealed interface AppSmartSong : SmartSong {
    data class Device(val item: MediaStoreItem) : AppSmartSong {
        override val title get() = item.title
        override val artist get() = item.artist
        override val album get() = item.album
        override val genre get() = item.genre
        override val year get() = item.year
        override val addedAt: Long get() = item.createdAt
        override val trackNumber get() = item.trackNumber
        override val durationMs get() = item.durationMs
    }

    /** A song of any other source, by what [io.sonora.core.playback.SourceCollections] read of it. */
    class Source(val song: CollectedSong) : AppSmartSong {
        private val track get() = song.of.track
        val uri get() = track.uri
        override val title get() = track.title
        override val artist get() = track.artists.firstOrNull()?.name
        override val album get() = track.album?.title
        override val genre get() = track.genres.joinToString(", ").ifEmpty { null }
        override val year get() = track.year
        override val addedAt get() = song.of.addedAt
        override val trackNumber get() = track.trackNumber
        override val durationMs get() = track.durationMs
    }
}

/** The device songs of [library] that [playlist]'s rules pick. */
internal fun AppGraph.smartDeviceSongs(playlist: SmartPlaylist, library: List<MediaStoreItem>, stats: SmartStats, now: Long): List<MediaStoreItem> =
    smartPlaylists.pick(playlist, library.map(AppSmartSong::Device), stats, now).map { it.item }

/** The smart playlists' ids and names, for surfaces outside the Library (Android Auto). */
fun smartPlaylistNames(graph: AppGraph): List<Pair<Long, String>> = graph.smartPlaylists.all().map { it.id to it.name }

/** True for an id [smartPlaylistNames] gives: smart playlists sit below the system lists. */
fun isSmartPlaylistId(id: Long): Boolean = SmartPlaylist.isSmartId(id)

/** The device songs of smart playlist [id] right now; empty when it is gone, reads no device songs or there is no library. */
suspend fun smartPlaylistSongs(graph: AppGraph, id: Long): List<MediaStoreItem> {
    val playlist = graph.smartPlaylists.all().firstOrNull { it.id == id }?.takeIf { SmartPlaylist.DEVICE in it.sources } ?: return emptyList()
    val store = graph.mediaStore ?: return emptyList()
    val stats = SmartStats.load(graph)
    val library = store.allItems()
    return withContext(Dispatchers.Default) { graph.smartDeviceSongs(playlist, library, stats, Clock.System.now().toEpochMilliseconds()) }
}
