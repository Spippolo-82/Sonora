package io.ymusic.download

import kmpcommon.log.Logger
import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kmphttp.Response
import kmphttp.asyncSource
import okio.Buffer
import okio.buffer
import okio.use
import projectcommon.error.TechnicalException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** Where a server song's file is fetched: the url (credentials included) and the file's own extension when known. */
class ServerFile(val url: String, val extension: String? = null)

/**
 * Downloads a music server's song file byte for byte into one scratch, ready to publish: the server's file
 * already carries its tags and cover, so nothing is converted.
 */
internal class ServerFileDownloader(
    private val client: KmpHttpClient,
    private val userAgent: String,
    private val storage: DownloadStorage,
    private val source: (suspend (songId: String) -> ServerFile)?,
    private val logger: Logger?,
) {
    /**
     * The downloaded file's extension, its bytes in the [SERVER_SCRATCH] scratch. Bytes an earlier run left there
     * are kept when the server says, by the validator stored beside them, that its file is still the same one.
     */
    suspend fun download(task: DownloadTask, onDownloading: () -> Unit, onProgress: (done: Long, total: Long) -> Unit): String {
        val songId = task.serverSongId ?: throw TechnicalException("E70100", "server download: ${task.videoId} is not a server song")
        val resolve = source ?: throw TechnicalException("E70101", "server download: no music server source on this platform")
        val file = resolve(songId)
        onDownloading()
        val scratch = storage.scratch(task.id, SERVER_SCRATCH)
        val kept = storage.scratch(task.id, SERVER_VALIDATOR)
        val have = scratch.length()
        val validator = if (have > 0 && kept.length() > 0) kept.source().buffer().use { it.readUtf8() } else null
        var response = fetch(file.url, have.takeIf { validator != null }, validator)
        if (response.code == 416 || (response.code == 206 && rangeStart(response.header("content-range")) != have)) {
            response.close()
            response = fetch(file.url, null, null)
        }
        try {
            val resumed = validator != null && response.code == 206
            if (!response.isSuccessful || (response.code == 206 && !resumed)) throw TechnicalException("E70102", "server download: HTTP ${response.code}")
            val length = response.body.contentLength()
            if (!resumed) {
                scratch.delete()
                kept.delete()
                // A body of unknown length is made as it is sent (a transcode): no two runs give the same bytes.
                validatorOf(response.header("etag"), response.header("last-modified"))?.takeIf { length > 0 }?.let { now ->
                    kept.appendSink().use { it.writeUtf8(now) }
                }
            }
            var done = if (resumed) have else 0L
            val total = if (length > 0) done + length else -1L
            val body = response.body.asyncSource()
            val buffer = Buffer()
            var reported = TimeSource.Monotonic.markNow()
            scratch.appendSink().use { sink ->
                while (true) {
                    val read = body.read(buffer, CHUNK)
                    if (read == -1L) break
                    sink.write(buffer, read)
                    done += read
                    // Each report is a database write: a few a second, not one per chunk.
                    if (reported.elapsedNow() >= PROGRESS_EVERY) {
                        reported = TimeSource.Monotonic.markNow()
                        onProgress(done, if (total > 0) total else done)
                    }
                }
                sink.flush()
            }
            onProgress(done, if (total > 0) total else done)
            val extension = file.extension
                ?: extensionOf(response.header("content-disposition"))
                ?: extensionOfType(response.header("content-type"))
                ?: DEFAULT_EXTENSION
            logger?.log(Logger.Level.INFO, "server download: $done bytes" + (if (resumed) " ($have kept)" else "") + ", .$extension")
            return extension
        } finally {
            response.close()
        }
    }

    // identity: a byte offset means the same in the scratch and in the server's file.
    private suspend fun fetch(url: String, from: Long?, validator: String?): Response {
        val request = RequestBuilder().url(url).header("user-agent", userAgent).header("accept-encoding", "identity")
        if (from != null && validator != null) request.header("range", "bytes=$from-").header("if-range", validator)
        return client.execute(request.get().build())
    }

    private companion object {
        const val CHUNK = 64L * 1024
        val PROGRESS_EVERY = 300.milliseconds
        const val DEFAULT_EXTENSION = "mp3"
        const val SERVER_VALIDATOR = "server.validator"

        /** What `If-Range` takes: a strong entity tag, else the modification date. */
        fun validatorOf(etag: String?, lastModified: String?): String? =
            etag?.trim()?.takeIf { it.startsWith('"') } ?: lastModified?.trim()?.takeIf { it.isNotEmpty() }

        /** `bytes 1000-4999/5000` → 1000. */
        fun rangeStart(contentRange: String?): Long? =
            contentRange?.substringAfter("bytes ", "")?.substringBefore('-')?.trim()?.toLongOrNull()
        val SAFE_EXTENSION = Regex("[A-Za-z0-9]{1,5}")

        /** `attachment; filename="01 Song.flac"` → `flac`. */
        fun extensionOf(disposition: String?): String? {
            val name = disposition?.substringAfter("filename=", "")?.trim()?.trim('"')?.takeIf { it.isNotEmpty() } ?: return null
            return name.substringAfterLast('.', "").lowercase().takeIf(SAFE_EXTENSION::matches)
        }

        fun extensionOfType(contentType: String?): String? = when (contentType?.substringBefore(';')?.trim()?.lowercase()) {
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/mp4", "audio/x-m4a", "audio/aac" -> "m4a"
            "audio/ogg", "audio/vorbis" -> "ogg"
            "audio/opus" -> "opus"
            "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
            "audio/x-ms-wma" -> "wma"
            "audio/x-ape", "audio/ape" -> "ape"
            "audio/x-wavpack" -> "wv"
            else -> null
        }
    }
}

internal const val SERVER_SCRATCH = "server"
