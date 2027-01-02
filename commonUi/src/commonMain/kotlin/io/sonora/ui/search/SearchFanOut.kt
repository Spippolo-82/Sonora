package io.sonora.ui.search

import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.SearchResults
import io.sonora.core.spi.SourceQueries
import io.sonora.core.spi.server.ServerAccount
import io.sonora.ui.sources.CanonicalOpener
import io.sonora.ui.sources.menuKeyOf
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SourceAnswer
import kmpcommon.log.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull

private val ALL_TYPES = MediaEntityType.entries.toSet()
private const val LIMIT_PER_TYPE = 50

/**
 * Search's sources that answer through [SourceQueries.searchEach]: every registered source offering search whose
 * menu key Search asks, all at once, each answer shown as it comes. A source that fails answers with its error
 * and leaves the others' results in place.
 */
internal class SearchFanOut(
    private val queries: SourceQueries,
    private val servers: List<ServerAccount>,
    private val opener: CanonicalOpener,
    private val log: Logger?,
) {
    /** Each source's answer for [query], keyed by its menu key; only the sources keyed in [keys] are asked. */
    fun answers(query: String, keys: Set<String>): Flow<Pair<String, SourceAnswer>> =
        queries.searchEach(query, ALL_TYPES, LIMIT_PER_TYPE) { menuKeyOf(it, servers) in keys }.mapNotNull { answer ->
            val key = menuKeyOf(answer.source, servers) ?: return@mapNotNull null
            val results = answer.value
            key to if (results != null) {
                SourceAnswer(hits(key, results), failed = false)
            } else {
                log?.fork("unified-search", mapOf("source" to key))?.log(Logger.Level.WARN, "a source's search failed", answer.error)
                SourceAnswer(emptyList(), failed = true, error = answer.error)
            }
        }

    private fun hits(key: String, results: SearchResults): List<SearchHit> = buildList {
        results.tracks.forEachIndexed { index, track ->
            val line = listOfNotNull(track.artists.joinToString(", ") { it.name }.ifEmpty { null }, track.album?.title).joinToString(" · ")
            add(SearchHit(track.uri.toString(), SearchKind.Songs, key, track.title, line, track.artworkUrl, entity = track, liked = track.favorite, stars = track.rating) { opener.play(results.tracks, index) })
        }
        results.albums.forEach { album ->
            val line = listOfNotNull(album.artists.joinToString(", ") { it.name }.ifEmpty { null }, album.year?.toString()).joinToString(" · ")
            add(SearchHit(album.uri.toString(), SearchKind.Albums, key, album.title, line, album.artworkUrl, entity = album, liked = album.favorite, stars = album.rating) { opener.open(album) })
        }
        results.artists.forEach { artist ->
            add(SearchHit(artist.uri.toString(), SearchKind.Artists, key, artist.name, null, artist.artworkUrl, round = true, entity = artist, liked = artist.favorite, stars = artist.rating) { opener.open(artist) })
        }
        results.playlists.forEach { playlist ->
            add(SearchHit(playlist.uri.toString(), SearchKind.Playlists, key, playlist.name, playlist.owner, playlist.artworkUrl, entity = playlist) { opener.open(playlist) })
        }
    }
}
