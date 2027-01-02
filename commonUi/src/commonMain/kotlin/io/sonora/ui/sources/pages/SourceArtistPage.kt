package io.sonora.ui.sources.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaCard
import io.sonora.core.design.MediaCardRound
import io.sonora.core.design.MediaCardShape
import io.sonora.core.marks.markUri
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.spi.ArtistDetailsCapability
import io.sonora.core.spi.EntityPagesCapability
import io.sonora.core.spi.LibraryBrowsableCapability
import io.sonora.core.spi.Page
import io.sonora.core.spi.PageRequest
import io.sonora.ui.library.entityMenu
import io.sonora.ui.server.ARTIST_PICTURE
import io.sonora.ui.server.Biography
import io.sonora.ui.server.SectionHeading
import io.sonora.ui.server.WIDE_ALBUM_TILE
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CardTextBottom
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.DetailHero
import io.ymusic.ui.SERVER_PAGE
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemPress
import io.ymusic.ui.rememberCoverMark
import io.ymusic.ui.rememberItemMark
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.artist_similar
import io.ymusic.ui.resources.n_albums
import io.ymusic.ui.resources.nd_tab_albums
import io.ymusic.ui.server.ArtistWiki
import io.ymusic.ui.similarArtistsOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.last
import org.jetbrains.compose.resources.pluralStringResource

/** Every page [read] gives, each time with all it gave so far. */
internal fun <T> everyPage(read: suspend (PageRequest) -> Page<T>): Flow<List<T>> = flow {
    val all = mutableListOf<T>()
    var offset: Int? = 0
    while (offset != null) {
        val page = read(PageRequest(offset, SERVER_PAGE))
        all += page.items
        emit(all.toList())
        // A next page that does not move forward would never end.
        offset = page.nextOffset?.takeIf { it > offset!! }
    }
}

@Composable
internal fun SourceArtistPage(page: SourcePage, artist: CanonicalArtist) {
    val albumsState = page.load("albums") { page.offer<EntityPagesCapability>().artistAlbums(artist.uri) }
    val albums = albumsState.result?.getOrNull()
    val language = Locale.current.language
    // None of these is needed for the page to work: a failure just leaves its part out.
    val details = page.load("details") { page.offered<ArtistDetailsCapability>()?.artistDetails(artist.uri) }.result
    val told = details?.getOrNull()
    val wiki = if (details != null && told?.biography == null) {
        page.load("wikipedia page in $language") { ArtistWiki.summary(artist.name, language) }.result?.getOrNull()
    } else {
        null
    }
    val similar = when {
        told != null -> told.similar.distinctBy { it.uri }
        details != null -> page.load("similar artists") { similarHere(page, artist) }.result?.getOrNull().orEmpty()
        else -> emptyList()
    }
    val actions = rememberSourceActions(page.graph, page.coordinator)
    val mark = rememberItemMark(page.coordinator, artist.uri)
    val picture = told?.imageUrl ?: artist.artworkUrl ?: wiki?.imageUrl
    val albumCount = albums?.let { pluralStringResource(Res.plurals.n_albums, it.size, it.size) }

    fun playAll(albums: List<CanonicalAlbum>, shuffle: Boolean) = actions.run("play an artist") {
        val source = page.offer<EntityPagesCapability>()
        val tracks = albums.flatMap { source.albumTracks(it.uri) }
        actions.playNow(tracks, if (shuffle && tracks.isNotEmpty()) tracks.indices.random() else 0, shuffle, from = artist.name)
    }
    SourcePageFrame(page.onBack, entityMenu(artist.copy(artworkUrl = picture), onPage = true)?.entries.orEmpty()) { wide, columnsOf ->
        item {
            DetailHero(
                title = artist.name,
                cover = { shape -> ArtImage(picture, shape) { ThumbPlaceholder(Symbols.Outlined.Person, 64.dp) } },
                meta = albumCount,
                art = picture,
                round = true,
                coverSize = ARTIST_PICTURE,
                onPlay = albums?.takeIf { it.isNotEmpty() }?.let { { playAll(it, shuffle = false) } },
                onShuffle = albums?.takeIf { it.isNotEmpty() }?.let { { playAll(it, shuffle = true) } },
                liked = mark.liked,
                onLike = mark.toggleLike,
                rating = mark.rating,
                onRate = mark.rate,
            )
        }
        val biography = told?.biography ?: wiki?.extract
        biography?.let { item { Biography(it, fromWikipedia = told?.biography == null, pageUrl = wiki?.pageUrl) } }
        item { SectionHeading(Res.string.nd_tab_albums) }
        loadedRows(albumsState) { list ->
            val columns = if (wide) columnsOf(WIDE_ALBUM_TILE.value).coerceAtLeast(3) else 2
            items(list.chunked(columns), contentType = { "album-row" }) { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { album ->
                        MediaCard(
                            album.title,
                            width = Dp.Unspecified,
                            modifier = Modifier.weight(1f).clip(MediaCardShape).itemPress({ page.open(album) }, entityMenu(album)).padding(bottom = CardTextBottom),
                            subtitle = album.year?.toString(),
                        ) { shape ->
                            ArtImage(album.artworkUrl, shape) { ThumbPlaceholder(Symbols.Outlined.Album, 40.dp) }
                            CoverBadgeMarks(rememberCoverMark(album.uri, album.favorite, album.rating))
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (similar.isNotEmpty()) {
            item { SectionHeading(Res.string.artist_similar) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(similar, key = { it.uri.toString() }) { other ->
                        MediaCard(
                            other.name,
                            width = MediaCardRound,
                            modifier = Modifier.clip(MediaCardShape).itemPress({ page.open(other) }, entityMenu(other)).padding(bottom = CardTextBottom),
                            round = true,
                            overlay = { CoverBadgeMarks(rememberCoverMark(other.markUri(), other.favorite, other.rating), round = true) },
                        ) { shape ->
                            ArtImage(other.artworkUrl, shape) { ThumbPlaceholder(Symbols.Outlined.Person, 32.dp) }
                        }
                    }
                }
            }
        }
    }
}

/** The artists like [artist] that this source has too, in the order they resemble it. */
private suspend fun similarHere(page: SourcePage, artist: CanonicalArtist): List<CanonicalArtist> {
    val names = similarArtistsOf(page.graph, artist.name, page.graph.logger?.fork("source-page")).ifEmpty { return emptyList() }
    val source = page.offered<LibraryBrowsableCapability>() ?: return emptyList()
    val own = everyPage(source::artists).last().associateBy { it.name.lowercase() }
    return names.mapNotNull { own[it.lowercase()] }.filter { it.uri != artist.uri }.distinctBy { it.uri }
}
