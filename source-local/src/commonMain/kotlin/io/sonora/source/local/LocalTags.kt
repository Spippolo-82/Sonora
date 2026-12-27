package io.sonora.source.local

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LibraryFile
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.TagEditableCapability
import io.sonora.core.spi.TagEditorFeature
import io.sonora.core.spi.TagTarget

/** The library's files, retagged in place. */
internal class LocalTags(private val library: LocalLibrary) : TagEditableCapability {
    override fun canEditTags(track: MediaUri): Boolean = when (track.sourceType) {
        LocalSource.FILE_TYPE -> !track.entityId.startsWith("http://") && !track.entityId.startsWith("https://")
        else -> track.localId(MediaEntityType.Track) != null
    }

    override suspend fun tagTarget(track: MediaUri, editor: TagEditorFeature): TagTarget? = library.item(track)?.let { item ->
        editor.libraryTarget(LibraryFile(item.id, item.uri.toString(), item.title, item.bucketId, artUrl(item)))
    }
}
