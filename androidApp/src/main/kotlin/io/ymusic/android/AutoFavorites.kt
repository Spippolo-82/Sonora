package io.ymusic.android

import androidx.media3.common.MediaItem
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.ymusic.ui.AppGraph
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException

/**
 * Android Auto's favorite albums or artists: [listed], the ones the active server lists, then [beside], those with a
 * heart on the device and the other sources. Kept whole between pages, since one list may hold several sources.
 */
internal class AutoFavorites(
    private val graph: AppGraph,
    private val server: suspend () -> MusicServer?,
    private val listed: suspend (MusicServer) -> List<MediaItem>,
    private val beside: suspend (MusicServer?) -> List<MediaItem>,
) {
    @Volatile private var last: List<MediaItem>? = null

    /** The server's failure is thrown only where nothing else is found. */
    suspend fun rows(fresh: Boolean): List<MediaItem> {
        if (!fresh) last?.let { return it }
        val server = server()
        var failure: Exception? = null
        val own = try {
            server?.let { listed(it) }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("auto-favorites")?.log(Logger.Level.WARN, "the server's favorites could not be read, showing the others", e)
            failure = e
            emptyList()
        }
        val rows = own + beside(server)
        if (rows.isEmpty()) failure?.let { throw it }
        return rows.also { last = it }
    }
}

/** Every favorite album [server] lists; none where it lists no favorites. */
internal suspend fun favoriteAlbumsOf(server: MusicServer): List<ServerAlbum> = buildList {
    if (AlbumSort.Starred !in server.albumSorts) return@buildList
    do {
        val page = server.albums(AlbumSort.Starred, size, PAGE)
        addAll(page)
    } while (page.size == PAGE && size < MAX)
}

private const val PAGE = 500
private const val MAX = 2000
