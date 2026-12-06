package io.ymusic.ui.server

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.ymusic.ui.ArtImage
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.Showcase
import io.ymusic.ui.ShowcaseAction
import io.ymusic.ui.ShowcaseCoverShape
import io.ymusic.ui.ShowcaseSlide
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_song_count
import io.ymusic.ui.resources.showcase_radio
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val SHOWCASE_SIZE = 10

/**
 * Home's [Showcase] of albums: Play (hold to shuffle) and Radio.
 */
@Composable
internal fun ServerShowcase(
    server: MusicServer,
    log: Logger?,
    onAlbum: (ServerAlbum) -> Unit,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
) {
    val sort = listOf(AlbumSort.Random, AlbumSort.Recent).firstOrNull { it in server.albumSorts } ?: return
    var albums by remember(server) { mutableStateOf<List<ServerAlbum>?>(null) }
    LaunchedEffect(server) {
        albums = try {
            server.albums(sort, start = 0, count = SHOWCASE_SIZE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The shelves below ask the same server and show its error with a retry.
            log?.log(Logger.Level.WARN, "the home showcase could not list albums", e)
            emptyList()
        }
    }
    val list = albums?.takeIf { it.isNotEmpty() } ?: return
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

    Showcase(list, busy) { album ->
        val cover = rememberCover(server, album.coverId)
        ShowcaseSlide(
            title = album.name,
            subtitle = album.artist,
            facts = listOfNotNull(album.year?.toString(), stringResource(Res.string.nd_song_count, album.songCount)).joinToString(" · "),
            onOpen = { onAlbum(album) },
            primary = ShowcaseAction(
                Icons.Default.PlayArrow,
                stringResource(Res.string.nd_play_all),
                onClick = { play(album, shuffle = false) },
                onLongClick = { play(album, shuffle = true) },
            ),
            secondary = ShowcaseAction(Icons.Outlined.Radio, stringResource(Res.string.showcase_radio), onClick = {
                run("radio", album) {
                    val seed = server.albumSongs(album.id).firstOrNull() ?: return@run
                    val songs = listOf(seed) + server.similarSongs(seed.id, 50).filter { it.id != seed.id }
                    onPlay(songs, 0, false)
                }
            }),
        ) { ArtImage(cover, ShowcaseCoverShape) { ThumbPlaceholder(Icons.Outlined.Album, 48.dp) } }
    }
}
