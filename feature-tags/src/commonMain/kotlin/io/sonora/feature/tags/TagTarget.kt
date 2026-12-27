package io.sonora.feature.tags

import io.sonora.core.spi.CoverChange
import io.sonora.core.spi.LibraryFile
import io.sonora.core.spi.TagSnapshot
import io.sonora.core.spi.TagTarget
import io.sonora.core.spi.TrackTags

internal class LibraryTagTarget(private val editor: TagEditor, private val file: LibraryFile) : TagTarget {
    override val key: String = "library:${file.id}"

    override val fallbackTitle: String = file.title

    override val logProps: Map<String, String> = mapOf("mediaId" to file.id.toString())

    override suspend fun read(): TagSnapshot = editor.read(file)

    override suspend fun artUrl(): String? = file.artUrl

    override suspend fun write(tags: TrackTags, cover: CoverChange) = editor.write(file, tags, cover)

    override suspend fun close() = Unit
}
