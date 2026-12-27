package io.sonora.source.local

import io.sonora.core.model.MediaUri
import io.sonora.core.spi.CollectionTrack
import io.sonora.core.spi.LibraryTracksCapability
import io.sonora.core.spi.StreamSource
import io.sonora.core.spi.StreamableCapability
import kmpcommon.uri.filePath
import okio.Path.Companion.toPath

/** Playing a library song, and the whole library as its store holds it. */
internal class LocalTracks(private val library: LocalLibrary) :
    StreamableCapability,
    LibraryTracksCapability {
    override suspend fun resolveStream(track: MediaUri): StreamSource {
        val item = checkNotNull(library.item(track)) { "no library item for $track" }
        return if (item.uri.scheme.contentEquals("file")) {
            StreamSource.Local(item.uri.filePath().toPath(), item.mimeType)
        } else {
            StreamSource.Remote(item.uri.toString(), mimeType = item.mimeType)
        }
    }

    override suspend fun libraryTracks(): List<CollectionTrack> =
        library.store.allItems().map { CollectionTrack(it.toCanonical(), addedAt = it.createdAt) }
}
