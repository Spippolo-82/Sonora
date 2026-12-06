package io.ymusic.ui.server

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DesignColors
import io.ymusic.ui.LocalSnackbar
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
private val CoverShape = RoundedCornerShape(10.dp)

/**
 * Home's showcase, as in Rufin: an album full width on a band in the accent, its cover beside the title, artist and
 * facts, Play (hold to shuffle) and Radio under them. A swipe brings the next album; a tap on the cover opens it.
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
    val pager = rememberPagerState { list.size }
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

    HorizontalPager(pager, Modifier.fillMaxWidth()) { page ->
        val album = list[page]
        ShowcasePage(
            server,
            album,
            busy,
            onOpen = { onAlbum(album) },
            onPlay = { shuffle ->
                run("play", album) {
                    val songs = server.albumSongs(album.id)
                    if (songs.isNotEmpty()) onPlay(songs, if (shuffle) songs.indices.random() else 0, shuffle)
                }
            },
            onRadio = {
                run("radio", album) {
                    val seed = server.albumSongs(album.id).firstOrNull() ?: return@run
                    val songs = listOf(seed) + server.similarSongs(seed.id, 50).filter { it.id != seed.id }
                    onPlay(songs, 0, false)
                }
            },
        )
    }
}

@Composable
private fun ShowcasePage(
    server: MusicServer,
    album: ServerAlbum,
    busy: Boolean,
    onOpen: () -> Unit,
    onPlay: (shuffle: Boolean) -> Unit,
    onRadio: () -> Unit,
) {
    val cover = rememberCover(server, album.coverId)
    val accent = DesignColors.Accent
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val coverSize = ((maxWidth - 32.dp) * 0.3f).coerceIn(112.dp, 196.dp)
        val textStart = 16.dp + coverSize + 16.dp
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier.fillMaxWidth()
                    .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.75f).compositeOver(Color.Black))))
                    .padding(start = textStart, end = 16.dp, top = 24.dp, bottom = 12.dp)
                    .heightIn(min = coverSize * 0.9f - 20.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                Column {
                    Text(
                        album.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    album.artist?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Text(
                        listOfNotNull(album.year?.toString(), stringResource(Res.string.nd_song_count, album.songCount)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            Row(
                Modifier.padding(start = textStart, end = 16.dp, top = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShowcasePill(Icons.Default.PlayArrow, stringResource(Res.string.nd_play_all), primary = true, enabled = !busy, onClick = { onPlay(false) }, onLongClick = { onPlay(true) })
                ShowcasePill(Icons.Outlined.Radio, stringResource(Res.string.showcase_radio), primary = false, enabled = !busy, onClick = onRadio)
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        Box(
            Modifier.padding(start = 16.dp, top = 24.dp).size(coverSize)
                .shadow(14.dp, CoverShape)
                .clip(CoverShape)
                .combinedClickable(onClick = onOpen),
        ) {
            ArtImage(cover, CoverShape) { ThumbPlaceholder(Icons.Outlined.Album, 48.dp) }
        }
    }
}

/** Play (hold to shuffle) in the accent, Radio in a tonal fill. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShowcasePill(icon: ImageVector, label: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val container = if (primary) DesignColors.Accent else DesignColors.Ink.copy(alpha = 0.11f)
    val content = if (primary) Color.White else DesignColors.Ink
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(container)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
            .padding(start = 14.dp, end = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = content)
        Text(label, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}
