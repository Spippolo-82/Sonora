package io.ymusic.ui

import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.core.spi.playlists.SmartSong
import io.sonora.core.spi.server.ServerSong
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** A song a smart playlist's rules read, from this device's library, a music server's or YouTube. */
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

    data class Server(val accountId: String, val song: ServerSong) : AppSmartSong {
        override val title get() = song.title
        override val artist get() = song.artist
        override val album get() = song.album
        override val genre get() = song.genre
        override val year get() = song.year
        override val addedAt get() = song.addedAt
        override val trackNumber get() = song.track
        override val durationMs get() = song.durationMs
    }

    /**
     * YouTube tells no genre, year or track number; [addedAt] is when Sonora first heard it, null for a liked song not heard
     * yet; [liked]: in the account's liked songs.
     */
    data class YouTube(val item: PlayableItem.YtMedia, override val album: String?, override val addedAt: Long?, val liked: Boolean = false) : AppSmartSong {
        override val title get() = item.title.orEmpty()
        override val artist get() = item.artist
        override val genre: String? get() = null
        override val year: Int? get() = null
        override val trackNumber: Int? get() = null
        override val durationMs get() = item.durationMs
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
