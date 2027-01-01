package io.ymusic.android

import androidx.media3.common.MediaItem
import io.sonora.core.marks.favoriteAlbumsBeside
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.ymusic.ui.AppGraph
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException

/**
 * Android Auto's favorite albums: the ones the active server lists, then those with a heart on the device and the
 * other sources. Kept whole between pages, since one list may hold several sources.
 */
internal class AutoFavoriteAlbums(
    private val graph: AppGraph,
    private val server: suspend () -> MusicServer?,
    private val serverRow: suspend (MusicServer, ServerAlbum) -> MediaItem,
    private val otherRows: (List<CanonicalAlbum>) -> List<MediaItem>,
) {
    @Volatile private var last: List<MediaItem>? = null

    /** The server's failure is thrown only where nothing else is found. */
    suspend fun rows(fresh: Boolean): List<MediaItem> {
        if (!fresh) last?.let { return it }
        val server = server()
        var failure: Exception? = null
        val listed = try {
            server?.takeIf { AlbumSort.Starred in it.albumSorts }?.let { from -> everyAlbum(from).map { serverRow(from, it) } }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("auto-favorites")?.log(Logger.Level.WARN, "the server's favorite albums could not be read, showing the others", e)
            failure = e
            emptyList()
        }
        val rows = listed + otherRows(favoriteAlbumsBeside(graph, server))
        if (rows.isEmpty()) failure?.let { throw it }
        return rows.also { last = it }
    }

    private suspend fun everyAlbum(server: MusicServer): List<ServerAlbum> = buildList {
        do {
            val page = server.albums(AlbumSort.Starred, size, PAGE)
            addAll(page)
        } while (page.size == PAGE && size < MAX)
    }

    private companion object {
        const val PAGE = 500
        const val MAX = 2000
    }
}
