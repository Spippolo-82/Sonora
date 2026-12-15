package io.ymusic.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.ShowcaseFavorite
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** The showcase heart of [album], on a server that keeps favorite albums; it turns at once and back if the server refuses. */
@Composable
internal fun rememberShowcaseAlbumFavorite(server: MusicServer?, album: ServerAlbum, log: Logger?): ShowcaseFavorite? {
    if (server == null || !server.starsAlbums) return null
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var starred by remember(server, album.id, album.starred) { mutableStateOf(album.starred) }
    return ShowcaseFavorite(starred) {
        val now = starred
        starred = !now
        scope.launch {
            try {
                server.setAlbumStarred(album.id, !now)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                starred = now
                log?.fork("star", mapOf("album" to album.id))?.log(Logger.Level.WARN, "the showcase's album heart failed", e)
                snackbar(getString(errorText(e)))
            }
        }
    }
}
