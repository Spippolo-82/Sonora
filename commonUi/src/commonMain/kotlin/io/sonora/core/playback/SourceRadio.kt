package io.sonora.core.playback

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LibraryTracksCapability
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.SimilarTracksCapability
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.capability
import io.sonora.core.spi.has
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LocalRadio
import io.ymusic.ui.RadioTraits
import io.ymusic.ui.playhistory.titleKey
import io.ymusic.ui.similarArtistsOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** Whether radios can grow from this source's songs: it mixes songs like one itself, or lists the library to pick from. */
internal val MusicSourceExtension.makesRadio: Boolean
    get() = has<SimilarTracksCapability>() || capability<LibraryTracksCapability>()?.wholeLibrary == true

internal fun SourceRegistry.canStartRadio(track: MediaUri): Boolean = sourceFor(track)?.makesRadio == true

/** Up to [count] songs like [track] from its own source: the source's mix, else one made here from its whole library. */
internal suspend fun similarTracks(graph: AppGraph, track: MediaUri, count: Int): List<CanonicalTrack> {
    val sources = graph.core.sources
    sources.offer<SimilarTracksCapability>(track)?.let { return it.similarTracks(track, count) }
    val source = sources.sourceFor(track)?.takeIf { sources.canStartRadio(track) } ?: return emptyList()
    val library = graph.collections.songs(source).map { it.of.track }
    val seed = library.firstOrNull { it.uri == track } ?: return emptyList()
    val heard = graph.collections.heard(source)
    val similar = similarArtistsOf(graph, seed.artists.firstOrNull()?.name, graph.logger?.fork("radio"))
    return withContext(Dispatchers.Default) {
        LocalRadio.pick(
            seed,
            library,
            { it.radioTraits() },
            { heard[titleKey(it.artists.firstOrNull()?.name, it.title)] },
            similar,
            Clock.System.now().toEpochMilliseconds(),
            count,
        )
    }
}

private fun CanonicalTrack.radioTraits(): RadioTraits {
    val artist = artists.joinToString(", ") { it.name }.ifEmpty { null }
    return RadioTraits(titleKey(artist, title), artist, genres.joinToString(", ").ifEmpty { null }, album?.title, year)
}
