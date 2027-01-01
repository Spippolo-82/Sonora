package io.sonora.ui.nowplaying

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.marks.MarkedItem
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.EntityPagesCapability
import io.sonora.core.spi.TrackDetailsCapability
import io.sonora.ui.library.entityMenu
import io.sonora.ui.sources.pages.albumPage
import io.sonora.ui.sources.pages.artistNames
import io.sonora.ui.sources.pages.artistPage
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ContextAlbum
import io.ymusic.ui.ContextPage
import io.ymusic.ui.ContextSubject
import io.ymusic.ui.ContextTrack
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.minutes
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.ctx_albums
import io.ymusic.ui.songCount
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import projectcommon.error.TechnicalException

/** The track [item] plays, where its source can tell the album and the artist and has their pages; null for any other. */
@Composable
internal fun rememberTrackWithPages(graph: AppGraph, item: PlayableItem.LocalMedia?): State<MediaUri?> {
    val sources by graph.core.sources.activeSources.collectAsStateWithLifecycle()
    return produceState<MediaUri?>(null, item, sources) {
        value = null
        value = item?.let { graph.tracks.originOf(it) }?.takeIf {
            graph.core.sources.offer<TrackDetailsCapability>(it) != null && graph.core.sources.offer<EntityPagesCapability>(it) != null
        }
    }
}

/** The album or artist of [track], as its source tells them now; null when it has the track, or that page, no more. */
internal suspend fun pageOfTrack(graph: AppGraph, track: MediaUri, artist: Boolean): CanonicalEntity? {
    val details = graph.core.sources.offer<TrackDetailsCapability>(track)?.trackDetails(track) ?: return null
    return if (artist) details.artistPage(graph.core.sources) else details.albumPage(graph.core.sources)
}

/** [subject]'s album, or its artist's albums; [albumKey] is the uri of the artist's album the user opened. */
internal suspend fun sourceContextPage(
    coordinator: PlaybackCoordinator,
    subject: ContextSubject.Source,
    albumKey: String?,
    current: PlayableItem?,
): ContextPage {
    val graph = coordinator.graph
    val sources = graph.core.sources
    val browse = sources.offer<EntityPagesCapability>(subject.track) ?: missing("${subject.track}: its source is gone")
    val details = sources.offer<TrackDetailsCapability>(subject.track)?.trackDetails(subject.track) ?: missing("${subject.track} is gone from its source")
    val album = albumKey?.let(MediaUri::parse) ?: details.albumPage(sources)?.uri.takeIf { !subject.artist }
    if (album != null) {
        val tracks = browse.albumTracks(album)
        val first = tracks.firstOrNull() ?: details
        val playing = current?.let { graph.tracks.originOf(it) }
        return ContextPage(
            title = first.album?.title.orEmpty(),
            subtitle = listOfNotNull(first.artistNames(), songCount(tracks.size)).joinToString(" · "),
            art = first.artworkUrl,
            tracks = tracks.map { ContextTrack(it.title, minutes(it.durationMs), it.uri == playing, MarkedItem(it.uri, it.favorite, it.rating)) { entityMenu(it) } },
            albums = emptyList(),
            play = { index, shuffle -> play(coordinator, tracks, index, shuffle) },
            mark = album,
        )
    }
    val artist = details.artistPage(sources) ?: missing("${subject.track} names no artist or album page")
    val albums = browse.artistAlbums(artist.uri)
    return ContextPage(
        title = artist.name,
        subtitle = getPluralString(Res.plurals.ctx_albums, albums.size, albums.size),
        art = artist.artworkUrl,
        tracks = emptyList(),
        albums = albums.map { ContextAlbum(it.uri.toString(), it.title, it.year?.toString(), it.artworkUrl, MarkedItem(it.uri, it.favorite, it.rating)) { entityMenu(it) } },
        play = { _, _ -> },
        mark = artist.uri,
    )
}

private fun missing(why: String): Nothing = throw TechnicalException("E60103", why)

private fun play(coordinator: PlaybackCoordinator, tracks: List<CanonicalTrack>, index: Int, shuffle: Boolean) {
    coordinator.graph.processScope.launch {
        val (items, start) = coordinator.graph.tracks.queue(tracks, index)
        coordinator.playServer(items, start, shuffle)
    }
}
