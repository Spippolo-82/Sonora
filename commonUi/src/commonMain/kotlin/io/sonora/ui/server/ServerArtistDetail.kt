package io.sonora.ui.server

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.RatedKind
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerSong
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CardTextBottom
import io.ymusic.ui.CardTextInset
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.DetailCoverSize
import io.ymusic.ui.DetailHero
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalScrollHost
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.UiText
import io.ymusic.ui.chromeTinted
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resolve
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.artist_about
import io.ymusic.ui.resources.artist_less
import io.ymusic.ui.resources.artist_more
import io.ymusic.ui.resources.artist_similar
import io.ymusic.ui.resources.artist_wikipedia
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.nd_album_count
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_shuffle
import io.ymusic.ui.resources.nd_tab_albums
import io.ymusic.ui.server.ArtistWiki
import io.ymusic.ui.server.RatingStars
import io.ymusic.ui.server.errorText
import io.ymusic.ui.server.rememberRating
import kmpcommon.log.info
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** An artist's page: picture and name, Play and Shuffle over every album, the biography, albums, similar artists. */
@Composable
internal fun ArtistDetail(
    server: MusicServer,
    artist: ServerArtist,
    onAlbum: (ServerAlbum) -> Unit,
    onArtist: (ServerArtist) -> Unit,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    onBack: () -> Unit,
    onShare: ((picture: String?) -> Unit)? = null,
) {
    val albumsState = rememberLoad(artist.id) { server.artistAlbums(artist.id) }
    val albums = albumsState.result?.getOrNull()
    val language = androidx.compose.ui.text.intl.Locale.current.language
    // Neither is needed for the page to work: a failure just leaves its part out.
    val info = rememberLoad("info-${artist.id}") { server.artistInfo(artist.id) }.result?.getOrNull()
    val wiki = if (info != null && info.biography == null) {
        rememberLoad("wiki-${artist.name}-$language") { ArtistWiki.summary(artist.name, language) }.result?.getOrNull()
    } else {
        null
    }
    val cover = rememberCover(server, artist.coverId)
    val picture = info?.imageUrl ?: cover ?: wiki?.imageUrl
    val scope = rememberCoroutineScope()
    var playing by remember(artist.id) { mutableStateOf(false) }
    var playFailed by remember(artist.id) { mutableStateOf<UiText?>(null) }
    val playAll: (Boolean) -> Unit = { shuffle ->
        val list = albums
        if (list != null && !playing) {
            playing = true
            playFailed = null
            scope.launch {
                try {
                    val songs = list.flatMap { server.albumSongs(it.id) }
                    if (songs.isNotEmpty()) onPlay(songs, if (shuffle) songs.indices.random() else 0, shuffle)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    playFailed = errorText(e)
                } finally {
                    playing = false
                }
            }
        }
    }
    val albumCount = albums?.let { stringResource(Res.string.nd_album_count, it.size) }
    val (artistStars, rateArtist) = rememberRating(server, RatedKind.Artist, artist.id)
    val storedStar = if (server.starsArtists) rememberLoad("star-${artist.id}") { server.isArtistStarred(artist.id) }.result?.getOrNull() else null
    var starred by remember(artist.id, storedStar) { mutableStateOf(storedStar) }
    val toggleStar: () -> Unit = {
        val now = starred
        if (now != null) {
            starred = !now
            playFailed = null
            scope.launch {
                try {
                    server.setArtistStarred(artist.id, !now)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    starred = now
                    playFailed = errorText(e)
                }
            }
        }
    }

    @Composable
    fun PlayButtons(inline: Boolean) {
        Row(
            if (inline) Modifier.padding(top = 20.dp) else Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val grow = if (inline) Modifier else Modifier.weight(1f)
            Button(onClick = { playAll(false) }, enabled = albums != null && !playing, modifier = grow) {
                Icon(Symbols.Default.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.nd_play_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(onClick = { playAll(true) }, enabled = albums != null && !playing, modifier = grow) {
                Icon(Symbols.Default.Shuffle, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.nd_shuffle), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (inline) DetailExtrasButtons(starred, toggleStar, null)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_DETAIL
        val columns = if (wide) ((maxWidth - 32.dp) / WIDE_ALBUM_TILE).toInt().coerceAtLeast(3) else 2
        val listState = rememberLazyListState()
        TrackScroll { listState.canScrollBackward }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current + 16.dp)) {
            item {
                Row(Modifier.fillMaxWidth().chromeTinted(LocalScrollHost.current), verticalAlignment = Alignment.CenterVertically) {
                    BackBar(onBack)
                    Spacer(Modifier.weight(1f))
                    onShare?.let { share ->
                        IconButton(onClick = { share(picture) }, modifier = Modifier.padding(4.dp)) {
                            Icon(Symbols.Outlined.Share, stringResource(Res.string.cd_share))
                        }
                    }
                }
            }
            if (wide) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(ARTIST_PICTURE).clip(androidx.compose.foundation.shape.CircleShape)) {
                            ArtImage(picture, androidx.compose.foundation.shape.CircleShape) { ThumbPlaceholder(Symbols.Outlined.Person, 64.dp) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(artist.name, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            albumCount?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                            }
                            artistStars?.let { RatingStars(it, rateArtist, Modifier.padding(top = 8.dp).offset(x = (-6).dp), size = 20.dp) }
                            PlayButtons(inline = true)
                        }
                    }
                }
            } else {
                item {
                    val ready = albums != null && !playing
                    DetailHero(
                        title = artist.name,
                        cover = { shape -> ArtImage(picture, shape) { ThumbPlaceholder(Symbols.Outlined.Person, 64.dp) } },
                        meta = albumCount,
                        art = picture,
                        round = true,
                        coverSize = ARTIST_PICTURE,
                        onPlay = if (ready) ({ playAll(false) }) else null,
                        onShuffle = if (ready) ({ playAll(true) }) else null,
                        liked = starred,
                        onLike = toggleStar,
                        rating = artistStars,
                        onRate = rateArtist,
                    )
                }
            }
            playFailed?.let { item { Text(it.resolve(), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) } }
            val biography = info?.biography ?: wiki?.extract
            if (biography != null) {
                item { Biography(biography, fromWikipedia = info?.biography == null, pageUrl = wiki?.pageUrl) }
            }
            item { SectionHeading(Res.string.nd_tab_albums) }
            when {
                albumsState.result == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
                albums == null -> item { ServerErrorNotice(albumsState.result.exceptionOrNull()!!, albumsState.retry) }
                albums.isEmpty() -> item { Empty() }
                else -> items(albums.chunked(columns), contentType = { "album-row" }) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { album -> Box(Modifier.weight(1f)) { GridAlbum(server, album) { onAlbum(album) } } }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            val similar = info?.similar.orEmpty()
            if (similar.isNotEmpty()) {
                item { SectionHeading(Res.string.artist_similar) }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(similar, key = { it.id.ifEmpty { it.name } }) { other ->
                            Column(
                                Modifier.width(96.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = other.id.isNotEmpty()) { onArtist(other) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                val otherCover = rememberCover(server, other.coverId)
                                Box(Modifier.size(84.dp).clip(androidx.compose.foundation.shape.CircleShape)) {
                                    ArtImage(otherCover, androidx.compose.foundation.shape.CircleShape) { ThumbPlaceholder(Symbols.Outlined.Person, 32.dp) }
                                }
                                Text(other.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(label: StringResource) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** The biography, a few lines until tapped when it has more; Wikipedia's says so and links its page. */
@Composable
private fun Biography(text: String, fromWikipedia: Boolean, pageUrl: String?) {
    var expanded by remember(text) { mutableStateOf(false) }
    var cut by remember(text) { mutableStateOf(false) }
    val canExpand = cut || expanded
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(enabled = canExpand) { expanded = !expanded }
            .padding(16.dp),
    ) {
        Text(stringResource(Res.string.artist_about), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) cut = it.hasVisualOverflow },
            modifier = Modifier.padding(top = 6.dp),
        )
        val wikipedia = pageUrl?.takeIf { fromWikipedia }
        if (canExpand || wikipedia != null) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (canExpand) {
                        Text(
                            stringResource(if (expanded) Res.string.artist_less else Res.string.artist_more),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (wikipedia != null) TextButton(onClick = { uriHandler.openUri(wikipedia) }) { Text(stringResource(Res.string.artist_wikipedia)) }
            }
        }
    }
}

@Composable
internal fun GridAlbum(server: MusicServer, album: ServerAlbum, showArtist: Boolean = false, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(bottom = CardTextBottom)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))) {
            ArtImage(cover, RoundedCornerShape(12.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 40.dp) }
            CoverBadgeMarks(album.starred, album.rating)
        }
        Column(Modifier.padding(horizontal = CardTextInset)) {
            Text(album.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            val line = if (showArtist) listOfNotNull(album.artist, album.year?.toString()).joinToString(" · ") else album.year?.toString()
            line?.takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

internal val DETAIL_COVER = DetailCoverSize
private val ARTIST_PICTURE = 180.dp
