package io.sonora.feature.tags.reader

import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.tags.FileTagReader
import io.sonora.core.spi.tags.FileTags
import io.sonora.core.spi.tags.RangeRead

/** Installs the tag reader of network-folder libraries; it needs no ffmpeg, so every shell installs it. */
fun installTagReader(features: FeatureRegistry) = features.install<FileTagReader>(AudioTagReader)

/** MP3 (ID3v2), FLAC, Ogg Vorbis/Opus and MP4/M4A tags. */
object AudioTagReader : FileTagReader {
    override suspend fun read(name: String, size: Long, read: RangeRead): FileTags = read(name, size, read, withLyrics = false)

    /** The lyrics written in the file's tags (ID3 USLT, Vorbis LYRICS, MP4 ©lyr), or null. */
    override suspend fun lyrics(name: String, size: Long, read: RangeRead): String? = read(name, size, read, withLyrics = true).lyrics

    private suspend fun read(name: String, size: Long, read: RangeRead, withLyrics: Boolean): FileTags {
        val file = Chunks(read, size)
        val head = file.bytes(0, 12)
        val tags = when {
            head.startsWith("fLaC") -> flac(file, 0)
            head.startsWith("ID3") -> {
                val end = id3End(head)
                if (file.bytes(end, 4).startsWith("fLaC")) flac(file, end) else mp3(file, size, withLyrics)
            }
            head.startsWith("OggS") -> ogg(file, size)
            head.size >= 8 && head.ascii(4, 4) == "ftyp" -> mp4(file, size)
            name.substringAfterLast('/').substringAfterLast('.', "").lowercase() == "mp3" -> mp3(file, size, withLyrics)
            else -> FileTags()
        }
        return if (withLyrics) tags else tags.copy(lyrics = null)
    }
}
