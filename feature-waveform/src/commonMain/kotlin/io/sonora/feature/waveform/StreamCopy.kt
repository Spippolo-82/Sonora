package io.sonora.feature.waveform

import kmpcommon.io.AsyncSource
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kmphttp.asyncSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

/** Brings a stream to a passing file for the decoder, in its lightest form where the server makes one. */
internal class StreamCopy(private val http: KmpHttpClient, private val fileSystem: FileSystem) {
    suspend fun fetch(url: String, target: Path) {
        val light = lightCopy(url)
        if (light != null) {
            try {
                download(light, target)
                return
            } catch (e: HttpStatusException) {
                // A server that refuses the transcode still serves the file itself, fetched next.
            }
        }
        download(url, target)
    }

    fun discard(path: Path) {
        fileSystem.delete(path, mustExist = false)
    }

    private suspend fun download(url: String, target: Path) = withContext(Dispatchers.IO) {
        val request = RequestBuilder().url(url).get().build()
        http.execute(request).use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            target.parent?.let(fileSystem::createDirectories)
            fileSystem.sink(target).buffer().use { sink ->
                val source: AsyncSource = response.body.asyncSource()
                val chunk = Buffer()
                var total = 0L
                while (true) {
                    val read = source.read(chunk, CHUNK)
                    if (read == -1L) break
                    total += read
                    if (total > MAX_BYTES) throw IOException("the stream is over ${MAX_BYTES / 1_000_000} MB; it is not measured")
                    sink.write(chunk, read)
                }
                sink.flush()
            }
        }
    }

    private companion object {
        const val CHUNK = 64 * 1024L
        const val MAX_BYTES = 400_000_000L
    }
}

/** A Subsonic stream address asked as 64 kbit/s MP3, a tenth of a lossless file; null for any other address. */
internal fun lightCopy(url: String): String? {
    val query = url.indexOf('?')
    if (query < 0) return null
    val path = url.substring(0, query)
    if (!path.endsWith("/rest/stream") && !path.endsWith("/rest/stream.view")) return null
    val kept = url.substring(query + 1).split('&').filter {
        val name = it.substringBefore('=')
        name != "format" && name != "maxBitRate"
    }
    return path + "?" + (kept + listOf("format=mp3", "maxBitRate=64")).joinToString("&")
}
