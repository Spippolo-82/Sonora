package io.sonora.core.spi

import okio.Path

/** The tags the editor shows; an empty field has no tag. */
data class TrackTags(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val year: String = "",
    val track: String = "",
    val genre: String = "",
)

/** A file's tags as read, whether its format can carry a cover and already does, and whether the user may change it. */
data class TagSnapshot(val tags: TrackTags, val coverSupported: Boolean, val hasCover: Boolean, val writable: Boolean = true)

/** What happens to a file's embedded picture on save. */
sealed interface CoverChange {
    data object Keep : CoverChange

    data object Remove : CoverChange

    /** A picture the editor staged in its work directory. */
    data class Replace(val path: Path) : CoverChange
}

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

    /** The message the user sees for a failure only this target knows, or null to let the editor word it. */
    suspend fun failureMessage(error: Throwable): String? = null
}

/** A device library file as the editor takes it: a save rescans it into the library folder [folderId]. */
class LibraryFile(val id: Long, val uri: String, val title: String, val folderId: Long?, val artUrl: String?)

/** Tag editing with ffmpeg, where the platform ships it. */
interface TagEditorFeature : AppFeatureComponent {
    /** The lyrics written in the tags of the file at [uri], null when it has none. */
    suspend fun embeddedLyrics(uri: String): String?

    /** The `.lrc` file beside the file at [uri], or null. */
    suspend fun sidecarLyrics(uri: String): String?

    /** The tags of a work copy, as [workFile] named it. */
    suspend fun readCopy(path: Path): TagSnapshot

    /** A fresh path in the work directory for a copy of a remote file. */
    suspend fun workFile(name: String): Path

    suspend fun deleteWorkFile(path: Path)

    /** Writes [input] with [tags] and [cover] to [output], the audio copied as it is. */
    suspend fun rewrite(input: Path, output: Path, tags: TrackTags, cover: CoverChange)

    /** The editor's view of a device library file, rewritten in place. */
    fun libraryTarget(file: LibraryFile): TagTarget

    /** Opens the editor on [target]. */
    fun edit(target: TagTarget)
}
