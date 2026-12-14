package io.ymusic.ui.files

import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.tags.FileTagReader
import kotlin.concurrent.Volatile

/**
 * The tags of files in network folders, read by the [FileTagReader] the shell installed (:feature-tags). Without one,
 * as on a shell that installs none, every file reads as untagged.
 */
object TagReader {
    @Volatile
    private var features: FeatureRegistry? = null

    internal fun use(features: FeatureRegistry) {
        this.features = features
    }

    suspend fun read(name: String, size: Long, read: RangeRead): FileTags = reader()?.read(name, size, read) ?: FileTags()

    /** The lyrics written in the file's tags, or null. */
    suspend fun lyrics(name: String, size: Long, read: RangeRead): String? = reader()?.lyrics(name, size, read)

    private fun reader(): FileTagReader? = features?.get<FileTagReader>()
}
