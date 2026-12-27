package io.sonora.source.local

import io.sonora.core.model.MediaUri
import io.sonora.core.spi.BackingStoreCapability
import io.sonora.core.spi.FileDeletionCapability
import io.sonora.core.spi.LibraryScanCapability
import io.sonora.core.spi.LibraryScanResult
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.SourceCapability
import kotlin.reflect.KClass

/**
 * The device library as a source. Its store, scans, file deletion and everything about a song at hand stay offered
 * while the user has the source switched off ([browsable] false), since downloads and the play history live in it too;
 * only its browsing, search and playlists go.
 */
class LocalMusicSourceExtension(val library: LocalLibrary, browsable: Boolean = true) : MusicSourceExtension {
    override val id: String = LocalSource.INSTANCE_ID
    override val sourceType: String = LocalSource.SOURCE_TYPE

    /** The device library has no name of its own. */
    override val displayName: String = ""

    override val capabilities: Set<SourceCapability> = buildSet {
        add(Store(library))
        add(LocalTracks(library))
        add(LocalTags(library))
        if (library.canScan) add(Scans(library))
        if (library.canDelete) add(Deletion(library))
        if (browsable) {
            add(LocalCatalog(library))
            add(LocalPlaylists(library))
        }
    }

    private class Store(private val library: LocalLibrary) : BackingStoreCapability {
        override fun <T : Any> backingStore(type: KClass<T>): T? {
            val store = library.store
            @Suppress("UNCHECKED_CAST")
            return if (type.isInstance(store)) store as T else null
        }
    }

    private class Scans(private val library: LocalLibrary) : LibraryScanCapability {
        override suspend fun rescan(folderUri: String?, onProgress: (scanned: Int) -> Unit): LibraryScanResult =
            library.rescan(folderUri, onProgress)
    }

    private class Deletion(private val library: LocalLibrary) : FileDeletionCapability {
        override suspend fun deleteFromDisk(track: MediaUri) = library.deleteFromDisk(track)
    }
}
