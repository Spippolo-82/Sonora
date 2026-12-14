package io.sonora.core.spi.tags

import io.sonora.core.spi.AppFeatureComponent

/** Where a file keeps its embedded picture: [length] bytes at [offset]. */
data class EmbeddedPicture(val offset: Long, val length: Int, val mimeType: String?)

/** What a music file says about itself; every field null when the file does not say it. */
data class FileTags(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val track: Int? = null,
    val disc: Int? = null,
    val year: Int? = null,
    val durationMs: Long? = null,
    val gainDb: Double? = null,
    val albumGainDb: Double? = null,
    val trackPeak: Double? = null,
    val albumPeak: Double? = null,
    val picture: EmbeddedPicture? = null,
    /** Only read by [FileTagReader.lyrics]; the index never keeps it. */
    val lyrics: String? = null,
)

/** Reads [length] bytes of a file from [offset]; fewer at its end. */
fun interface RangeRead {
    // ByteArray: tag parsing walks small fixed-size headers in memory.
    suspend fun read(offset: Long, length: Int): ByteArray
}

/**
 * Reads tags, duration, ReplayGain and the embedded picture's place from a music file through ranged reads, so a
 * file in a network folder is read in a few small requests.
 */
interface FileTagReader : AppFeatureComponent {
    suspend fun read(name: String, size: Long, read: RangeRead): FileTags

    /** The lyrics written in the file's tags, or null. */
    suspend fun lyrics(name: String, size: Long, read: RangeRead): String?
}
