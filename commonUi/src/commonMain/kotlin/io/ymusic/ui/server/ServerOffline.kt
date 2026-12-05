package io.ymusic.ui.server

import io.ymusic.download.DownloadFormat
import io.ymusic.download.DownloadRequest
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadState
import io.ymusic.download.SERVER_SONG_PREFIX
import io.ymusic.download.ServerFile
import io.ymusic.download.serverSongId
import io.ymusic.player.PlayableItem
import io.ymusic.settings.SettingsStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.IOException
import projectcommon.error.TechnicalException

/**
 * Server songs kept on the device: the original files go through the Downloads queue (and into the Library),
 * and a server queue plays a song's downloaded copy instead of streaming it.
 */
object ServerOffline {
    private val mutex = Mutex()
    private var cached: Pair<ServerAccount, MusicServer>? = null

    /** For the shell's download service: where [songId]'s file is fetched from the signed-in server. */
    suspend fun file(settings: SettingsStore, songId: String): ServerFile {
        val account = ServerSettings.account(settings)
            ?: throw TechnicalException("E93101", "server download: no server signed in")
        val server = mutex.withLock {
            cached?.takeIf { it.first == account }?.second
                ?: MusicServer.create(account, settings).also { cached = account to it }
        }
        return server.downloadFile(songId)
    }

    /** The downloaded copies of server songs, by song id. */
    suspend fun downloaded(downloads: DownloadService?): Map<String, String> {
        downloads ?: return emptyMap()
        return downloads.snapshot()
            .filter { it.state == DownloadState.COMPLETED }
            .mapNotNull { task -> task.serverSongId?.let { id -> task.fileUri?.let { id to it } } }
            .toMap()
    }

    /** Queues [songs] for download, skipping ones downloaded or on their way; the number queued. */
    suspend fun download(downloads: DownloadService, server: MusicServer, songs: List<ServerSong>): Int {
        val present = downloads.snapshot().filter { !it.state.isTerminal || it.state == DownloadState.COMPLETED }
            .mapNotNullTo(HashSet()) { it.serverSongId }
        val missing = songs.distinctBy { it.id }.filter { it.id !in present }
        for (song in missing) {
            downloads.enqueue(
                DownloadRequest(
                    videoId = SERVER_SONG_PREFIX + song.id,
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

    /**
     * The queue for a tap on [songs]`[index]`: each song from its downloaded copy when there is one; offline, only
     * the downloaded ones (then the start moves to the next one there is).
     */
    suspend fun queue(
        server: MusicServer,
        songs: List<ServerSong>,
        index: Int,
        downloads: DownloadService?,
    ): Pair<List<PlayableItem.LocalMedia>, Int> {
        val local = downloaded(downloads)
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
                )
                else -> null
            }
            item?.let { i to it }
        }
        val start = kept.indexOfFirst { it.first >= index }.takeIf { it >= 0 } ?: 0
        return kept.map { it.second } to start
    }

    private const val COVER_SIZE = 600
}
