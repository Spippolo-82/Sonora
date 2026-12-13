package io.ymusic.ui.tags

import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.localArtUrl

/** A song whose tags the editor opens: a library file, or a file in a network folder. */
interface TagTarget {
    /** Stable while the editor is open; the dialog keys its state on it. */
    val key: String

    val fallbackTitle: String

    val logProps: Map<String, String>

    suspend fun read(): TagSnapshot

    /** The picture the file carries now, for the editor to show; only asked once [read] says it has one. */
    suspend fun artUrl(): String?

    suspend fun write(tags: TrackTags, cover: CoverChange)

    /** Drops whatever [read] kept for the save; called once when the editor closes. */
    suspend fun close()
}

internal class LibraryTagTarget(private val editor: TagEditor, private val item: MediaStoreItem) : TagTarget {
    override val key: String = "library:${item.id}"

    override val fallbackTitle: String = item.title

    override val logProps: Map<String, String> = mapOf("mediaId" to item.id.toString())

    override suspend fun read(): TagSnapshot = editor.read(item)

    override suspend fun artUrl(): String = localArtUrl(item)

    override suspend fun write(tags: TrackTags, cover: CoverChange) = editor.write(item, tags, cover)

    override suspend fun close() = Unit
}
