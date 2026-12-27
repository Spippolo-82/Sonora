package io.sonora.feature.tags

import io.sonora.core.spi.CoverChange
import io.sonora.core.spi.LibraryFile
import io.sonora.core.spi.TagEditorFeature
import io.sonora.core.spi.TagSnapshot
import io.sonora.core.spi.TagTarget
import io.sonora.core.spi.TrackTags
import io.ymusic.download.Ffmpeg
import io.ymusic.mediascanner.MediaScanner
import kmpcommon.WorkerThread
import kmpcommon.uri.Uri
import kmpcommon.uri.filePath
import kmpcommon.uri.fileUri
import kmpffmpeg.metadata.FfmpegMetadataGetter
import kmpffmpeg.metadata.MediaFileMetadata
import kmpffmpeg.metadata.StreamMetadata
import kmpffmpeg.metadata.isAttachedThumbnail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.buffer
import okio.use
import projectcommon.error.TechnicalException

/** A library file, copied to a local path ffmpeg reads and back over the original. */
interface LocalMediaFiles {
    @WorkerThread
    fun copyOut(uri: String, target: Path)

    @WorkerThread
    fun replace(uri: String, source: Path)

    /** The text of the file beside [uri] with the same name and [extension] (`song.lrc` for `song.mp3`), or null. */
    @WorkerThread
    fun readSibling(uri: String, extension: String): String? {
        if (!uri.startsWith("file:")) return null
        val path = Uri.parse(uri).filePath()
        val sibling = (path.substringBeforeLast('.') + "." + extension).toPath()
        return if (FileSystem.SYSTEM.exists(sibling)) FileSystem.SYSTEM.read(sibling) { readUtf8() } else null
    }
}

/**
 * Reads and rewrites a library file's tags and embedded cover with ffmpeg, stream-copying the audio, then
 * rescans the file so the Library shows the new tags.
 */
class TagEditor(
    private val ffmpeg: Ffmpeg,
    private val metadata: FfmpegMetadataGetter,
    private val files: LocalMediaFiles,
    private val scanner: MediaScanner,
    private val workDir: Path,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) : TagEditorFeature {
    private var staged = 0

    /** One rewrite at a time: they share the work files. */
    private val writing = Mutex()

    /** The song the editor is open on, or null. */
    val editing = MutableStateFlow<TagTarget?>(null)

    override fun edit(target: TagTarget) {
        editing.value = target
    }

    override fun libraryTarget(file: LibraryFile): TagTarget = LibraryTagTarget(this, file)

    /** The lyrics written in the tags of the file at [uri], null when it has none. */
    override suspend fun embeddedLyrics(uri: String): String? =
        metadata.getMetadata(Uri.parse(uri), timeoutMs = 10_000).container.metadataMap.lyrics.values.firstOrNull { !it.isNullOrBlank() }

    /** The `.lrc` file beside the file at [uri], or null. */
    override suspend fun sidecarLyrics(uri: String): String? = withContext(Dispatchers.IO) {
        files.readSibling(uri, "lrc") ?: files.readSibling(uri, "LRC")
    }

    internal suspend fun read(file: LibraryFile): TagSnapshot = snapshotOf(metadata.getMetadata(Uri.parse(file.uri), timeoutMs = 10_000))

    /** The tags of a work copy, as [workFile] named it. */
    override suspend fun readCopy(path: Path): TagSnapshot = snapshotOf(metadata.getMetadata(fileUri(path.toString()), timeoutMs = 10_000))

    /** A fresh path in the work directory for a copy of a remote file. */
    override suspend fun workFile(name: String): Path = withContext(Dispatchers.IO) {
        fileSystem.createDirectories(workDir)
        workDir / "$name-${staged++}"
    }

    override suspend fun deleteWorkFile(path: Path) = withContext(Dispatchers.IO) { fileSystem.delete(path, mustExist = false) }

    private fun snapshotOf(info: MediaFileMetadata): TagSnapshot {
        val tags = info.container.metadataMap
        fun tag(vararg keys: String) = keys.firstNotNullOfOrNull { key -> tags.all.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value }
            ?.trim().orEmpty()
        val parsed = TrackTags(
            title = tag("title"),
            artist = tag("artist", "performer"),
            album = tag("album"),
            albumArtist = tag("album_artist", "album artist", "albumartist"),
            year = tag("date", "year").take(4),
            track = tag("track", "tracknumber").substringBefore('/'),
            genre = tag("genre"),
        )
        return TagSnapshot(parsed, coverSupported = formatOf(info)?.picture == true, hasCover = info.hasCover())
    }

    /** Copies [source] into a work file the next [write] can embed; its path is a fresh name each time. */
    suspend fun stageCover(source: Source): Path = withContext(Dispatchers.IO) {
        fileSystem.createDirectories(workDir)
        val path = workDir / "cover-${staged++}"
        source.use { input -> fileSystem.write(path) { writeAll(input) } }
        path
    }

    internal suspend fun write(file: LibraryFile, tags: TrackTags, cover: CoverChange) {
        writing.withLock {
            val input = workDir / "tag-in"
            val output = workDir / "tag-out"
            withContext(Dispatchers.IO) {
                fileSystem.createDirectories(workDir)
                files.copyOut(file.uri, input)
            }
            var keepInput = false
            try {
                rewrite(input, output, tags, cover)
                withContext(Dispatchers.IO) {
                    if ((fileSystem.metadata(output).size ?: 0L) == 0L) throw TechnicalException("E94007", "the tag rewrite of ${file.uri} is empty")
                    try {
                        files.replace(file.uri, output)
                    } catch (e: Exception) {
                        // A content uri is written in place, so a failed write may have cut the song short.
                        try {
                            files.replace(file.uri, input)
                        } catch (restoring: Exception) {
                            keepInput = true
                            e.addSuppressed(restoring)
                            throw TechnicalException("E94008", "the song could not be put back; its copy is at $input", cause = e)
                        }
                        throw e
                    }
                }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    if (!keepInput) fileSystem.delete(input, mustExist = false)
                    fileSystem.delete(output, mustExist = false)
                }
            }
        }
        scanner.scan(Uri.parse(file.uri), intoBucket = file.folderId).collect()
        if (cover is CoverChange.Replace) withContext(Dispatchers.IO) { fileSystem.delete(cover.path, mustExist = false) }
    }

    /** Writes [input] with [tags] and [cover] to [output], the audio copied as it is. */
    override suspend fun rewrite(input: Path, output: Path, tags: TrackTags, cover: CoverChange) {
        val info = metadata.getMetadata(fileUri(input.toString()), timeoutMs = 10_000)
        val format = formatOf(info) ?: throw TechnicalException("E94001", "no tag writer for container ${info.container.name}")
        ffmpeg.run(args(input, output, info, format, tags, cover))
    }

    private fun args(input: Path, output: Path, info: MediaFileMetadata, format: Format, tags: TrackTags, cover: CoverChange) = buildList {
        add("-i"); add("file:$input")
        val newCover = (cover as? CoverChange.Replace)?.path?.takeIf { format.picture }
        if (newCover != null) {
            add("-f"); add("image2"); add("-c:v"); add(if (isPng(newCover)) "png" else "mjpeg"); add("-i"); add("file:$newCover")
        }
        if (info.hasVideo()) {
            add("-map"); add("0")
        } else {
            add("-map"); add("0:a")
            if (cover == CoverChange.Keep && format.picture && info.hasCover()) { add("-map"); add("0:v") }
        }
        if (newCover != null) {
            add("-map"); add("1:v:0")
            add("-disposition:v:0"); add("attached_pic")
            add("-metadata:s:v:0"); add("title=Album cover")
            add("-metadata:s:v:0"); add("comment=Cover (front)")
        }
        add("-c"); add("copy")
        add("-map_metadata"); add("0")
        listOf(
            "title" to tags.title,
            "artist" to tags.artist,
            "album" to tags.album,
            "album_artist" to tags.albumArtist,
            "date" to tags.year,
            "track" to tags.track,
            "genre" to tags.genre,
        ).forEach { (key, value) -> add("-metadata"); add("$key=${value.trim()}") }
        if (format.muxer == "mp3") { add("-id3v2_version"); add("3"); add("-write_id3v1"); add("0") }
        add("-f"); add(format.muxer); add("file:$output")
    }

    private fun isPng(path: Path): Boolean = fileSystem.source(path).buffer().use { it.request(4) && it.readByteString(4).hex() == "89504e47" }

    private class Format(val muxer: String, val picture: Boolean)

    private fun formatOf(info: MediaFileMetadata): Format? {
        val name = info.container.name
        val video = info.hasVideo()
        return when {
            "mp3" in name -> Format("mp3", picture = true)
            "flac" in name -> Format("flac", picture = true)
            "mp4" in name || "m4a" in name -> if (video) Format("mp4", picture = false) else Format("ipod", picture = true)
            "ogg" in name -> Format("ogg", picture = false)
            "matroska" in name -> Format("matroska", picture = false)
            "wav" in name -> Format("wav", picture = false)
            else -> null
        }
    }

    private fun MediaFileMetadata.hasCover() = streams.any { it is StreamMetadata.Video && it.isAttachedThumbnail() }
}
