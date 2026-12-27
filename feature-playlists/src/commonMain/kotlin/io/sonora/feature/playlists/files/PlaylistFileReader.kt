package io.sonora.feature.playlists.files

import io.sonora.core.spi.playlists.ImportedPlaylist
import io.sonora.core.spi.playlists.PlaylistFiles
import io.sonora.core.spi.playlists.UnknownPlaylistFileException
import kmpcommon.log.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.BufferedSource
import okio.ByteString.Companion.decodeHex
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.buffer
import okio.openZip
import okio.use
import kotlin.random.Random

/** Tells a playlist file's format by its content: the picker gives no file name. */
internal class PlaylistFileReader(
    private val log: Logger? = null,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    private val workDir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY,
) : PlaylistFiles {
    override suspend fun read(source: Source): List<ImportedPlaylist> = withContext(Dispatchers.IO) {
        val found = source.buffer().use { input ->
            if (input.request(ZIP_MAGIC.size.toLong()) && input.peek().readByteString(ZIP_MAGIC.size.toLong()) == ZIP_MAGIC) readZip(input) else parse(text(input), name = null)
        }
        found.filter { it.songs.isNotEmpty() }.ifEmpty { throw UnknownPlaylistFileException("no playlist with songs in the file") }
    }

    private fun readZip(input: BufferedSource): List<ImportedPlaylist> {
        val copy = workDir / "playlists-${Random.nextLong().toULong()}.zip"
        try {
            fileSystem.write(copy) { writeAll(input) }
            val zip = try {
                fileSystem.openZip(copy)
            } catch (e: IOException) {
                throw UnknownPlaylistFileException("the archive cannot be opened", e)
            }
            return zip.listRecursively("/".toPath()).filter { isPlaylistFile(it.name) }.sortedBy { it.name }.toList().flatMap { path ->
                val content = zip.source(path).buffer().use(::text)
                val name = path.name.substringBeforeLast('.').replace('_', ' ').trim()
                // One odd file (a CSV of something else) does not spoil the archive's playlists.
                try {
                    parse(content, name)
                } catch (e: UnknownPlaylistFileException) {
                    log?.log(Logger.Level.INFO, "a file of the archive holds no playlist", e)
                    emptyList()
                }
            }
        } finally {
            fileSystem.delete(copy, mustExist = false)
        }
    }

    /** Of Spotify's archive only the playlists and the saved songs; the listening history is large and not asked for. */
    private fun isPlaylistFile(name: String): Boolean {
        val lower = name.lowercase()
        return when (lower.substringAfterLast('.', "")) {
            "csv", "m3u", "m3u8" -> !lower.startsWith("._")
            "json" -> lower == "yourlibrary.json" || SPOTIFY_PLAYLISTS.matches(lower)
            else -> false
        }
    }

    private fun parse(text: String, name: String?): List<ImportedPlaylist> {
        val start = text.trimStart()
        return when {
            start.isEmpty() -> emptyList()
            start.startsWith('{') || start.startsWith('[') -> parseJsonPlaylists(start, name)
            start.startsWith("<?xml") || start.startsWith("<!DOCTYPE plist") || start.startsWith("<plist") -> parseApplePlist(start)
            start.startsWith("#EXTM3U") || start.startsWith("#EXTINF") -> listOf(parseM3u(start, name))
            else -> parseTable(start, name)
        }
    }

    /** The whole file as text: a playlist is parsed at once, and Apple Music writes its text files in UTF-16. */
    private fun text(input: BufferedSource): String {
        if (input.request(MAX_TEXT + 1)) throw UnknownPlaylistFileException("the file is too large for a playlist")
        val head = input.buffer.snapshot(minOf(input.buffer.size, 2L).toInt()).hex()
        return when (head) {
            "fffe" -> utf16(input, littleEndian = true)
            "feff" -> utf16(input, littleEndian = false)
            else -> input.readUtf8().removePrefix("\uFEFF")
        }
    }

    private fun utf16(input: BufferedSource, littleEndian: Boolean): String {
        input.skip(2)
        return buildString {
            while (input.request(2)) append((if (littleEndian) input.readShortLe() else input.readShort()).toInt().toChar())
        }
    }

    private companion object {
        val ZIP_MAGIC = "504b0304".decodeHex()
        val SPOTIFY_PLAYLISTS = Regex("""playlist\d*\.json""")
        const val MAX_TEXT = 64L * 1024 * 1024
    }
}
