package io.ymusic.player

import androidx.annotation.Keep
import io.ymusic.mse.FileAvSource
import projectcommon.net.HostCredentials
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI

/** The server answered the stream's request with an error status. */
internal class HttpStatusException(val status: Int) : IOException("HTTP $status")

/**
 * An http(s) stream for `file_av`, read with range requests: the desktop libav has no network protocols. Reads
 * run on the player thread and block; [cancel] from any thread unblocks them for good.
 */
internal class HttpStreamSource(private val url: String) : FileAvSource {
    @Volatile private var cancelled = false

    @Volatile private var connection: HttpURLConnection? = null

    private var input: InputStream? = null
    private var position = 0L
    private var size = -1L

    /** Why the last read or seek failed; null after a success. */
    @Volatile var failure: IOException? = null
        private set

    fun cancel() {
        cancelled = true
        connection?.disconnect()
    }

    @Keep
    override fun read(buf: ByteArray, len: Int): Int = attempt(-1) {
        val stream = input ?: connect(position)
        val n = stream.read(buf, 0, len)
        if (n < 0) {
            0
        } else {
            position += n
            n
        }
    }.toInt()

    @Keep
    override fun seek(pos: Long, whence: Int): Long = attempt(-1L) {
        when (whence) {
            FileAvSource.SIZE -> {
                if (size < 0 && input == null) connect(position)
                size
            }
            else -> {
                val target = when (whence) {
                    0 -> pos
                    1 -> position + pos
                    2 -> if (size >= 0) size + pos else return@attempt -1L
                    else -> return@attempt -1L
                }
                if (target < 0) return@attempt -1L
                val ahead = target - position
                val stream = input
                if (stream != null && ahead in 0..SKIP_LIMIT) {
                    skipFully(stream, ahead)
                    position = target
                } else if (ahead != 0L || stream == null) {
                    closeStream()
                    position = target
                }
                target
            }
        }
    }

    private inline fun attempt(failed: Long, block: () -> Number): Long = try {
        block().toLong().also { failure = null }
    } catch (e: IOException) {
        if (!cancelled) failure = e
        closeStream()
        failed
    }

    private fun connect(from: Long): InputStream {
        closeStream()
        if (cancelled) throw IOException("cancelled")
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = CONNECT_TIMEOUT_MS
        c.readTimeout = READ_TIMEOUT_MS
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "Sonora")
        HostCredentials.authorizationFor(url)?.let { c.setRequestProperty("Authorization", it) }
        if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
        connection = c
        if (cancelled) {
            c.disconnect()
            throw IOException("cancelled")
        }
        val status = c.responseCode
        val stream: InputStream = when (status) {
            HttpURLConnection.HTTP_PARTIAL -> {
                c.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull()?.let { size = it }
                BufferedInputStream(c.inputStream, BUFFER)
            }
            HttpURLConnection.HTTP_OK -> {
                c.contentLengthLong.takeIf { it >= 0 }?.let { size = it }
                BufferedInputStream(c.inputStream, BUFFER).also { if (from > 0) skipFully(it, from) }
            }
            RANGE_NOT_SATISFIABLE -> InputStream.nullInputStream()
            else -> {
                c.disconnect()
                throw HttpStatusException(status)
            }
        }
        input = stream
        position = from
        return stream
    }

    private fun skipFully(stream: InputStream, count: Long) {
        var left = count
        while (left > 0) {
            val n = stream.skip(left)
            if (n > 0) {
                left -= n
            } else if (stream.read() < 0) {
                throw IOException("the stream ended before byte ${position + count}")
            } else {
                left--
            }
        }
    }

    private fun closeStream() {
        input = null
        connection?.disconnect()
        connection = null
    }

    companion object {
        fun handles(path: String) = path.startsWith("http://", ignoreCase = true) || path.startsWith("https://", ignoreCase = true)

        private const val BUFFER = 256 * 1024
        private const val SKIP_LIMIT = 512L * 1024
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val RANGE_NOT_SATISFIABLE = 416
    }
}
