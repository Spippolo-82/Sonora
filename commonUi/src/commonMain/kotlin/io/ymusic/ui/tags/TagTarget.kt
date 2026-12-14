package io.ymusic.ui.tags

import io.sonora.core.spi.CoverChange
import io.sonora.core.spi.TagSnapshot
import io.sonora.core.spi.TagTarget
import io.sonora.core.spi.TrackTags
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.localArtUrl

internal class LibraryTagTarget(private val editor: TagEditor, private val item: MediaStoreItem) : TagTarget {
    override val key: String = "library:${item.id}"

    override val fallbackTitle: String = item.title

    override val logProps: Map<String, String> = mapOf("mediaId" to item.id.toString())

    override suspend fun read(): TagSnapshot = editor.read(item)

    override suspend fun artUrl(): String = localArtUrl(item)

    override suspend fun write(tags: TrackTags, cover: CoverChange) = editor.write(item, tags, cover)

    override suspend fun close() = Unit
}
