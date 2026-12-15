package io.ymusic.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerSong
import io.sonora.ui.server.rememberCover
import io.ymusic.ui.ArtImage
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.ServerAlbumsCodec
import io.ymusic.ui.Showcase
import io.ymusic.ui.ShowcaseAction
import io.ymusic.ui.ShowcaseCoverShape
import io.ymusic.ui.ShowcaseSlide
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.albumFacts
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberCachedLoad
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_shuffle
import io.ymusic.ui.resources.nd_play_all
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val SHOWCASE_SIZE = 10

/**
 * Home's [Showcase] of albums: Play, Shuffle and the heart.
 */
@Composable
internal fun ServerShowcase(
    server: MusicServer,
    log: Logger?,
    onAlbum: (ServerAlbum) -> Unit,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
) {
    val sort = listOf(AlbumSort.Random, AlbumSort.Recent).firstOrNull { it in server.albumSorts } ?: return
    // The shelves below ask the same server and show its error with a retry.
    val loaded = rememberCachedLoad("server-showcase:${server.account.id}", ServerAlbumsCodec, 0) {
        server.albums(sort, start = 0, count = SHOWCASE_SIZE)
    }
    val list = loaded.value?.takeIf { it.isNotEmpty() } ?: return
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    fun run(action: String, album: ServerAlbum, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.fork(action, mapOf("album" to album.id))?.log(Logger.Level.WARN, "the home showcase's $action failed", e)
                snackbar(getString(errorText(e)))
            } finally {
                busy = false
            }
        }
    }

    fun play(album: ServerAlbum, shuffle: Boolean) = run("play", album) {
        val songs = server.albumSongs(album.id)
        if (songs.isNotEmpty()) onPlay(songs, if (shuffle) songs.indices.random() else 0, shuffle)
    }

    Showcase(list, busy, atTop = true) { album ->
        val cover = rememberCover(server, album.coverId)
        ShowcaseSlide(
            title = album.name,
            subtitle = album.artist,
            facts = albumFacts(album.year, album.songCount, album.durationMs),
            onOpen = { onAlbum(album) },
            primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.nd_play_all), onClick = { play(album, shuffle = false) }),
            secondary = ShowcaseAction(Symbols.Default.Shuffle, stringResource(Res.string.cd_shuffle), onClick = { play(album, shuffle = true) }),
            favorite = rememberShowcaseAlbumFavorite(server, album, log),
            art = cover,
        ) { ArtImage(cover, ShowcaseCoverShape) { ThumbPlaceholder(Symbols.Outlined.Album, 48.dp) } }
    }
}
