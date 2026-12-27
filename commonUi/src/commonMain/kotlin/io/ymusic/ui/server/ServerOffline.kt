package io.ymusic.ui.server

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.playback.SourceTracks
import io.sonora.core.spi.DownloadableCapability
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.StreamItem
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServers
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerSong
import io.ymusic.download.DownloadFormat
import io.ymusic.download.DownloadRequest
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadState
import io.ymusic.download.DownloadTask
import io.ymusic.download.SERVER_SONG_PREFIX
import io.ymusic.download.ServerFile
import io.ymusic.download.serverSongId
import io.ymusic.player.PlayableItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.IOException
import projectcommon.error.TechnicalException

/**
 * Server songs kept on the device: the original files go through the Downloads queue (and into the Library),
 * and a server queue plays a song's downloaded copy instead of streaming it.
 */
object ServerOffline {
    private val mutex = Mutex()
    private val cached = HashMap<ServerAccount, MusicServer>()

    /**
     * For the shell's download service: where a song's file is fetched. [ref] is a [SourceTracks.refOf], or a bare
     * song id (queued before there could be several servers) for the active server.
     */
    suspend fun file(servers: MusicServers, sources: SourceRegistry, ref: String): ServerFile {
        if (ref.startsWith(STREAM_REF)) return ServerFile(ref.removePrefix(STREAM_REF))
        MediaUri.parse(ref)?.let { track ->
            val source = sources.offer<DownloadableCapability>(track) ?: throw TechnicalException("E93102", "download: the song's source was removed")
            return source.downloadFile(track).let { ServerFile(it.url, it.extension) }
        }
        val accountId = ref.substringBefore('/', "")
        val account = accountId.takeIf { it.isNotEmpty() }?.let { servers.accountById(it) }
            ?: servers.account().takeIf { accountId.isEmpty() }
            ?: throw TechnicalException("E93101", "server download: the song's server was removed")
        val server = mutex.withLock { cached.getOrPut(account) { servers.create(account) } }
        val file = server.downloadFile(songIdOf(ref))
        return ServerFile(file.url, file.extension)
    }

    private fun songIdOf(ref: String): String = ref.substringAfter('/')

    /** The server song [uri] plays: one of [server]'s streams, or a song's downloaded copy. */
    suspend fun songIdOf(server: MusicServer, uri: String, downloads: DownloadService?): String? =
        server.songIdOf(uri) ?: downloaded(downloads, server).entries.firstOrNull { it.value == uri }?.key

    /** The downloaded copies of [server]'s songs, by song id. */
    suspend fun downloaded(downloads: DownloadService?, server: MusicServer): Map<String, String> {
        downloads ?: return emptyMap()
        return downloads.snapshot()
            .filter { it.state == DownloadState.COMPLETED }
            .mapNotNull { task -> task.songOn(server)?.let { id -> task.fileUri?.let { id to it } } }
            .toMap()
    }

    /** The song of [server] this task downloads; a task queued before servers had ids counts for any server. */
    private fun DownloadTask.songOn(server: MusicServer): String? {
        val ref = serverSongId?.takeIf { !it.startsWith(STREAM_REF) } ?: return null
        val owner = ref.substringBefore('/', "")
        return songIdOf(ref).takeIf { owner.isEmpty() || owner == server.account.id }
    }

    /** Queues [songs] for download, skipping ones downloaded or on their way; the number queued. */
    suspend fun download(downloads: DownloadService, server: MusicServer, songs: List<ServerSong>): Int {
        val present = downloads.snapshot().filter { !it.state.isTerminal || it.state == DownloadState.COMPLETED }
            .mapNotNullTo(HashSet()) { it.songOn(server) }
        val missing = songs.distinctBy { it.id }.filter { it.id !in present }
        for (song in missing) {
            downloads.enqueue(
                DownloadRequest(
                    videoId = SERVER_SONG_PREFIX + server.account.id + "/" + song.id,
                    title = song.title,
                    artist = song.artist,
                    thumbnailUrl = song.coverId?.let { server.coverUrl(it, COVER_SIZE) },
                    format = DownloadFormat.SERVER_FILE,
                    fileName = listOfNotNull(song.artist, song.title).joinToString(" - "),
                ),
            )
        }
        return missing.size
    }

    /** Queues [tracks] of any source for download, skipping ones downloaded or on their way; the number queued. */
    suspend fun downloadTracks(downloads: DownloadService, tracks: List<CanonicalTrack>): Int {
        val present = downloads.snapshot().filter { !it.state.isTerminal || it.state == DownloadState.COMPLETED }
            .mapNotNullTo(HashSet()) { it.serverSongId }
        val missing = tracks.distinctBy { it.uri }.mapNotNull { track -> SourceTracks.refOf(track.uri)?.takeIf { it !in present }?.let { it to track } }
        for ((ref, track) in missing) {
            val artist = track.artists.firstOrNull()?.name
            downloads.enqueue(
                DownloadRequest(
                    videoId = SERVER_SONG_PREFIX + ref,
                    title = track.title,
                    artist = artist,
                    thumbnailUrl = track.artworkUrl,
                    format = DownloadFormat.SERVER_FILE,
                    fileName = listOfNotNull(artist, track.title).joinToString(" - "),
                ),
            )
        }
        return missing.size
    }

    /** The streams downloaded as they are ([downloadStreams]), each address with its finished task. */
    suspend fun downloadedStreams(downloads: DownloadService): List<Pair<String, DownloadTask>> =
        downloads.snapshot().filter { it.state == DownloadState.COMPLETED }.mapNotNull { task ->
            task.serverSongId?.takeIf { it.startsWith(STREAM_REF) }?.let { it.removePrefix(STREAM_REF) to task }
        }

    /** Queues [streams] for download as they are, skipping ones downloaded or on their way; the number queued. */
    suspend fun downloadStreams(downloads: DownloadService, streams: List<StreamItem>): Int {
        val present = downloads.snapshot().filter { !it.state.isTerminal || it.state == DownloadState.COMPLETED }
            .mapNotNullTo(HashSet()) { it.serverSongId }
        val missing = streams.distinctBy { it.url }.filter { STREAM_REF + it.url !in present }
        for (stream in missing) {
            downloads.enqueue(
                DownloadRequest(
                    videoId = SERVER_SONG_PREFIX + STREAM_REF + stream.url,
                    title = stream.title,
                    artist = stream.artist,
                    thumbnailUrl = stream.artworkUrl,
                    format = DownloadFormat.SERVER_FILE,
                    fileName = listOfNotNull(stream.artist, stream.title).joinToString(" - "),
                ),
            )
        }
        return missing.size
    }

    /**
     * The queue for a tap on [songs]`[index]`: each song from its downloaded copy when there is one; offline, only
     * the downloaded ones (then the start moves to the next one there is).
     */
    suspend fun queue(
        server: MusicServer,
        songs: List<ServerSong>,
        index: Int,
        downloads: DownloadService?,
    ): Pair<List<PlayableItem.LocalMedia>, Int> = withContext(Dispatchers.Default) {
        val local = downloaded(downloads, server)
        val streams = try {
            server.playable(songs)
        } catch (e: IOException) {
            if (songs.none { it.id in local }) throw e
            null
        }
        val kept = songs.mapIndexedNotNull { i, song ->
            val file = local[song.id]
            val item = when {
                streams != null && file != null -> streams[i].copy(uri = file)
                streams != null -> streams[i]
                file != null -> PlayableItem.LocalMedia(
                    uri = file,
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    durationMs = song.durationMs,
                    loudnessGainDb = song.gainDb,
                    albumGainDb = song.albumGainDb,
                    trackPeak = song.trackPeak,
                    albumPeak = song.albumPeak,
                )
                else -> null
            }
            item?.let { i to it }
        }
        val start = kept.indexOfFirst { it.first >= index }.takeIf { it >= 0 } ?: 0
        kept.map { it.second } to start
    }

    private const val COVER_SIZE = 600

    /** A download ref of a stream fetched from its address as it is, such as a podcast episode. */
    internal const val STREAM_REF = "stream:"
}
