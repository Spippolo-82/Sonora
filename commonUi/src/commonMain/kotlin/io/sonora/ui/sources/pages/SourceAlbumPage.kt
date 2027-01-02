package io.sonora.ui.sources.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MenuEntry
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.EntityPagesCapability
import io.sonora.ui.playlists.LocalPlaylistAdder
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DetailChip
import io.ymusic.ui.DetailHero
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.albumFacts
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberItemMark
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.nd_download
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SourceAlbumPage(page: SourcePage, album: CanonicalAlbum) {
    val state = page.loadTracks("songs") { page.offer<EntityPagesCapability>().albumTracks(album.uri) }
    val tracks = state.result?.getOrNull()
    val actions = rememberSourceActions(page.graph, page.coordinator)
    val menu = rememberSourceSongMenu(actions, page.open, album.uri)
    val mark = rememberItemMark(page.coordinator, album.uri)
    val playing by rememberPlayingTrack(page.graph)
    val kept by rememberKeptTracks(page.graph)
    val downloads = downloadChips(actions, tracks)
    val cover = album.artworkUrl ?: tracks?.firstNotNullOfOrNull { it.artworkUrl }
    val year = album.year ?: tracks?.mapNotNull { it.year }?.distinct()?.singleOrNull()
    val artistNames = album.artists.joinToString(", ") { it.name }.ifEmpty { null }
    val artist = album.artists.firstNotNullOfOrNull { artist -> artist.uri?.let { CanonicalArtist(it, artist.name) } }
    val facts = tracks?.let { albumFacts(year, it.size, it.totalMs()) }.orEmpty()
    SourcePageFrame(page.onBack, songsEntries(actions, tracks) + shareEntries(actions, album.copy(artworkUrl = cover))) { wide, _ ->
        item {
            DetailHero(
                title = album.title,
                cover = { shape -> ArtImage(cover, shape) { ThumbPlaceholder(Symbols.Outlined.Album, 64.dp) } },
                subtitle = artistNames,
                onSubtitle = artist?.let { { page.open(it) } },
                facts = facts,
                art = cover,
                onPlay = tracks?.takeIf { it.isNotEmpty() }?.let { { actions.play(it, 0, shuffle = false, from = album.title) } },
                onShuffle = tracks?.takeIf { it.isNotEmpty() }?.let { { actions.play(it, it.indices.random(), shuffle = true, from = album.title) } },
                liked = mark.liked,
                onLike = mark.toggleLike,
                rating = mark.rating,
                onRate = mark.rate,
                chips = downloads,
            )
        }
        loadedRows(state) { songs ->
            val style = SongListStyle(numbered = true, sourceIcon = null, wide = wide, playing = playing, kept = kept)
            // The page names the album's artist: a row names its own only where it is another.
            sourceSongs(songs, style, { _, track -> menu(track) }, subtitle = { track -> track.artistNames()?.takeIf { it != artistNames } }) { actions.play(songs, it, from = album.title) }
        }
    }
}

/** What the page's menu does with all its songs together. */
@Composable
internal fun songsEntries(actions: SourceActions, tracks: List<CanonicalTrack>?): List<MenuEntry> {
    val songs = tracks?.takeIf { it.isNotEmpty() } ?: return emptyList()
    val adder = LocalPlaylistAdder.current
    return listOfNotNull(
        MenuEntry(stringResource(Res.string.queue_next), MenuIcons.PlayNext) { actions.queue(songs, next = true) },
        MenuEntry(stringResource(Res.string.queue_last), MenuIcons.AddToQueue) { actions.queue(songs, next = false) },
        adder?.let { MenuEntry(stringResource(Res.string.menu_add_to_playlist), MenuIcons.AddToPlaylist) { it.open { actions.items(songs) } } },
    )
}

@Composable
internal fun shareEntries(actions: SourceActions, entity: CanonicalEntity): List<MenuEntry> =
    listOfNotNull(actions.share(entity)?.let { MenuEntry(stringResource(Res.string.cd_share), MenuIcons.Share, it) })

/** The download button beside Play; none where the source's files cannot be kept. */
@Composable
internal fun downloadChips(actions: SourceActions, tracks: List<CanonicalTrack>?): List<DetailChip> =
    listOfNotNull(tracks?.let(actions::download)?.let { DetailChip(Symbols.Outlined.Download, stringResource(Res.string.nd_download), it) })

internal fun List<CanonicalTrack>.totalMs(): Long? = sumOf { it.durationMs ?: 0L }.takeIf { it > 0 }
