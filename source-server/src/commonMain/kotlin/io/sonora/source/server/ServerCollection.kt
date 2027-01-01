package io.sonora.source.server

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.CollectionTrack
import io.sonora.core.spi.LibraryTracksCapability
import io.sonora.core.spi.TrackMix
import io.sonora.core.spi.TrackMixCapability
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.SongSort

private const val PAGE = 500

/** Every song of the server, and the mixes its own play counts and favorites make. */
internal class ServerCollection(private val server: MusicServer, private val map: ServerMappers) :
    LibraryTracksCapability,
    TrackMixCapability {
    override suspend fun libraryTracks(): List<CollectionTrack> {
        val all = mutableListOf<CollectionTrack>()
        while (true) {
            val next = server.songs(SongSort.Title, LibraryFilter(), start = all.size, count = PAGE)
            next.mapTo(all) { map.collectionTrack(it) }
            if (next.size < PAGE) return all
        }
    }

    override val mixes: List<TrackMix>
        get() = TrackMix.entries.filter { mix ->
            when (mix) {
                TrackMix.Random -> server.songSorts.isNotEmpty()
                TrackMix.Favorites -> server.listsFavoriteSongs
                TrackMix.MostPlayed -> SongSort.MostPlayed in server.songSorts
            }
        }

    override suspend fun mixTracks(mix: TrackMix, count: Int): List<CanonicalTrack> = when (mix) {
        TrackMix.Random -> songs(SongSort.Random, LibraryFilter(), count)
        TrackMix.Favorites -> {
            val sort = if (SongSort.Random in server.songSorts) SongSort.Random else SongSort.Recent
            songs(sort, LibraryFilter(starred = true), count).shuffled()
        }
        TrackMix.MostPlayed -> songs(SongSort.MostPlayed, LibraryFilter(), count)
    }

    private suspend fun songs(sort: SongSort, filter: LibraryFilter, count: Int): List<CanonicalTrack> =
        server.songs(sort, filter, 0, count).map { map.track(it) }
}
