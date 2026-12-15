package io.sonora.ui.server

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.RatedKind
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerSong
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DetailChip
import io.ymusic.ui.DetailHero
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalScrollHost
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.ShowcaseFactsPill
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.albumFacts
import io.ymusic.ui.chromeTinted
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.favorite_add
import io.ymusic.ui.resources.favorite_remove
import io.ymusic.ui.resources.nd_download
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_shuffle
import io.ymusic.ui.server.RatingStars
import io.ymusic.ui.server.errorText
import io.ymusic.ui.server.rememberRating
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Play, Shuffle and Download under a page's header. */
@Composable
internal fun PlayActions(
    songs: () -> List<ServerSong>?,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    onDownload: ((List<ServerSong>) -> Unit)?,
    /** Buttons at their own width from the start, as in a page's wide header. */
    inline: Boolean = false,
    starred: Boolean? = null,
    onStar: () -> Unit = {},
    /** The favorite and download buttons; a narrow page shows them under its header with [DetailExtras]. */
    withExtras: Boolean = true,
) {
    Row(
        if (inline) Modifier.padding(top = 20.dp) else Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, if (inline) Alignment.Start else Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val grow = if (inline) Modifier else Modifier.weight(1f)
        Button(onClick = { songs()?.takeIf { it.isNotEmpty() }?.let { onPlay(it, 0, false) } }, modifier = grow) {
            Icon(Symbols.Default.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.nd_play_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(onClick = { songs()?.takeIf { it.isNotEmpty() }?.let { onPlay(it, it.indices.random(), true) } }, modifier = grow) {
            Icon(Symbols.Default.Shuffle, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.nd_shuffle), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (withExtras) DetailExtrasButtons(starred, onStar, onDownload?.let { download -> { songs()?.takeIf { it.isNotEmpty() }?.let(download) } })
    }
}

@Composable
internal fun DetailExtrasButtons(starred: Boolean?, onStar: () -> Unit, onDownload: (() -> Unit)?) {
    starred?.let { on ->
        FilledTonalIconToggleButton(checked = on, onCheckedChange = { onStar() }) {
            Icon(
                if (on) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
                stringResource(if (on) Res.string.favorite_remove else Res.string.favorite_add),
            )
        }
    }
    if (onDownload != null) {
        IconButton(onClick = onDownload) {
            Icon(Symbols.Outlined.Download, stringResource(Res.string.nd_download))
        }
    }
}

/** An album's or a playlist's page: the cover large, title and artist, the actions, then the songs. */
@Composable
internal fun SongsDetail(
    server: MusicServer,
    key: Any,
    load: suspend () -> List<ServerSong>,
    title: String,
    subtitle: String?,
    onSubtitle: (() -> Unit)?,
    year: Int?,
    coverId: String?,
    placeholder: androidx.compose.ui.graphics.vector.ImageVector,
    showArtists: Boolean,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    offline: Set<String>,
    onDownload: ((List<ServerSong>) -> Unit)?,
    onBack: () -> Unit,
    menu: ItemActions? = null,
    songMenu: (index: Int, ServerSong) -> ItemActions? = { _, _ -> null },
    /** The album whose favorite toggle shows, on a server that keeps favorite albums. */
    starAlbumId: String? = null,
    /** The album whose stars show, on a server that keeps ratings. */
    rateAlbum: ServerAlbum? = null,
    onError: (Throwable) -> Unit = {},
) {
    val state = rememberLoad(key, load)
    val playingId = playingSongId(server)
    val (albumStars, rateAlbumStars) = rememberRating(server, RatedKind.Album, rateAlbum?.id, rateAlbum?.rating)
    val scope = rememberCoroutineScope()
    val storedStar = starAlbumId?.let { id -> rememberLoad("album-star-$id") { server.isAlbumStarred(id) }.result?.getOrNull() }
    var starred by remember(starAlbumId, storedStar) { mutableStateOf(storedStar) }
    val toggleStar: () -> Unit = {
        val now = starred
        if (now != null && starAlbumId != null) {
            starred = !now
            scope.launch {
                try {
                    server.setAlbumStarred(starAlbumId, !now)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    starred = now
                    onError(e)
                }
            }
        }
    }
    val songs = state.result?.getOrNull()
    val downloadLabel = stringResource(Res.string.nd_download)
    val cover = rememberCover(server, coverId ?: songs?.firstOrNull()?.coverId)
    val facts = songs?.let { albumFacts(year, it.size, it.sumOf { song -> song.durationMs ?: 0L }.takeIf { ms -> ms > 0 }) }.orEmpty()
    val subtitleModifier = Modifier.clip(RoundedCornerShape(10.dp))
        .then(if (onSubtitle != null) Modifier.clickable(onClick = onSubtitle) else Modifier)
        .padding(horizontal = 6.dp, vertical = 2.dp)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_DETAIL
        val listState = rememberLazyListState()
        TrackScroll { listState.canScrollBackward }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current + 16.dp)) {
            item {
                Row(Modifier.fillMaxWidth().chromeTinted(LocalScrollHost.current), verticalAlignment = Alignment.CenterVertically) {
                    BackBar(onBack)
                    Spacer(Modifier.weight(1f))
                    if (menu != null) MoreMenu(menu, Modifier.padding(end = 8.dp), inFocusableItem = false)
                }
            }
            if (wide) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Box(Modifier.size(DETAIL_COVER).clip(RoundedCornerShape(20.dp))) {
                            ArtImage(cover, RoundedCornerShape(20.dp)) { ThumbPlaceholder(placeholder, 64.dp) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (subtitle != null) {
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 8.dp).offset(x = (-6).dp).then(subtitleModifier),
                                )
                            }
                            ShowcaseFactsPill(facts, MaterialTheme.colorScheme.onSurfaceVariant)
                            albumStars?.let { RatingStars(it, rateAlbumStars, Modifier.padding(top = 8.dp).offset(x = (-6).dp), size = 20.dp) }
                            PlayActions({ songs }, onPlay, onDownload, inline = true, starred = starred, onStar = toggleStar)
                        }
                    }
                }
                item { TrackTableHeader(showArtists) }
            } else {
                item {
                    DetailHero(
                        title = title,
                        cover = { shape -> ArtImage(cover, shape) { ThumbPlaceholder(placeholder, 64.dp) } },
                        subtitle = subtitle,
                        onSubtitle = onSubtitle,
                        facts = facts,
                        art = cover,
                        onPlay = songs?.takeIf { it.isNotEmpty() }?.let { { onPlay(it, 0, false) } },
                        onShuffle = songs?.takeIf { it.isNotEmpty() }?.let { { onPlay(it, it.indices.random(), true) } },
                        liked = starred,
                        onLike = toggleStar,
                        rating = albumStars,
                        onRate = rateAlbumStars,
                        chips = listOfNotNull(
                            onDownload?.let { download ->
                                DetailChip(Symbols.Outlined.Download, downloadLabel) { songs?.takeIf { it.isNotEmpty() }?.let(download) }
                            },
                        ),
                    )
                }
            }
            when {
                state.result == null -> item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
                songs == null -> item { ErrorBox(errorText(state.result.exceptionOrNull()!!), state.retry) }
                songs.isEmpty() -> item { Empty() }
                else -> itemsIndexed(songs, key = { i, s -> "$i-${s.id}" }) { index, song ->
                    val number = if (showArtists) index + 1 else song.track ?: (index + 1)
                    if (wide) {
                        TableTrackRow(song, number, showArtists, downloaded = song.id in offline, menu = songMenu(index, song), playing = song.id == playingId) { onPlay(songs, index, null) }
                    } else {
                        TrackRow(song, number = number, showArtist = showArtists, downloaded = song.id in offline, menu = songMenu(index, song), playing = song.id == playingId) { onPlay(songs, index, null) }
                    }
                }
            }
        }
    }
}

internal val WIDE_DETAIL = 720.dp
internal val WIDE_ALBUM_TILE = 190.dp
