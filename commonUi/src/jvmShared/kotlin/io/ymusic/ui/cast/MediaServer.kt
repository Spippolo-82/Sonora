package io.ymusic.ui.cast

import kmpcommon.log.Logger
import projectcommon.net.HostCredentials
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URI
import java.security.SecureRandom
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Something a cast device can fetch: its [length] and a stream from a byte offset. Without a length (a stream its
 * server makes as it sends it) it is served whole, from offset 0 only.
 */
class LocalMediaSource(val length: Long?, val mimeType: String?, val open: (offset: Long) -> InputStream)

/**
 * Serves published local files and relayed http(s) streams over HTTP on the LAN, with byte ranges so devices can
 * seek. Each gets an unguessable token; only what was published is reachable, and a relayed address never leaves
 * this device.
 */
class MediaServer(private val opener: (uri: String) -> LocalMediaSource?, log: Logger?) {
    private val log = log?.fork("cast-http")
    private val published = Collections.synchronizedMap(
        object : LinkedHashMap<String, Published>() {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Published>?) = size > MAX_PUBLISHED
        },
    )
    private val acceptor = Executors.newSingleThreadExecutor { r -> Thread(r, "cast-http-accept").apply { isDaemon = true } }
    private val pool = ThreadPoolExecutor(0, MAX_CLIENTS, 60, TimeUnit.SECONDS, SynchronousQueue()) { r -> Thread(r, "cast-http").apply { isDaemon = true } }
    private val random = SecureRandom()
    private var server: ServerSocket? = null

    private class Published(val source: LocalMediaSource, val mimeType: String)

    /** Must run off the main thread: it may open the server socket, and relaying an http(s) stream asks its server. */
    @Synchronized
    fun publish(uri: String, mimeType: String, deviceHost: String): String? {
        val source = if (uri.startsWith("http://") || uri.startsWith("https://")) remoteSource(uri) else opener(uri)
        source ?: return null
        val address = localAddressToward(deviceHost)
        val port = ensureStarted()
        val token = ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) }
        published[token] = Published(source, mimeType)
        val ext = uri.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").takeIf { it.length in 2..4 } ?: "bin"
        return "http://${address.hostAddress}:$port/m/$token/media.$ext"
    }

    private fun ensureStarted(): Int {
        server?.takeIf { !it.isClosed }?.let { return it.localPort }
        val socket = ServerSocket()
        socket.bind(InetSocketAddress(0))
        server = socket
        acceptor.execute {
            while (!socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (e: SocketException) {
                    if (!socket.isClosed) log?.log(Logger.Level.WARN, "the cast media server stopped accepting", e)
                    break
                }
                try {
                    pool.execute { serve(client) }
                } catch (e: RejectedExecutionException) {
                    log?.log(Logger.Level.INFO, "the cast media server is busy, a client was refused", e)
                    try {
                        client.close()
                    } catch (closing: IOException) {
                        log?.log(Logger.Level.DEBUG, "closing a refused cast client failed", closing)
                    }
                }
            }
        }
        return socket.localPort
    }

    private fun serve(client: Socket): Unit = client.use {
        try {
            it.soTimeout = 30_000
            val input = BufferedInputStream(it.getInputStream())
            val requestLine = readLine(input) ?: return@use
            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readLine(input) ?: return@use
                if (line.isEmpty()) break
                if (headers.size >= MAX_HEADERS) throw IOException("too many request headers")
                val colon = line.indexOf(':')
                if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
            val parts = requestLine.split(' ')
            val method = parts.getOrNull(0).orEmpty()
            val chunked = parts.getOrNull(2) != "HTTP/1.0"
            val token = parts.getOrNull(1)?.removePrefix("/m/")?.substringBefore('/')
            val entry = token?.let(published::get)
            val out = it.getOutputStream()
            if (method != "GET" && method != "HEAD") return@use respond(out, "405 Method Not Allowed")
            entry ?: return@use respond(out, "404 Not Found")
            val mime = entry.source.mimeType ?: entry.mimeType
            val length = entry.source.length
            if (length == null) {
                serveWhole(out, method == "HEAD", entry.source, mime, chunked)
            } else {
                serveRange(out, method == "HEAD", entry.source, length, mime, headers["range"])
            }
        } catch (e: SocketException) {
            // The device closing a connection mid-transfer (a seek, a stop) is normal.
            log?.log(Logger.Level.DEBUG, "a cast client went away", e)
        } catch (e: IOException) {
            log?.log(Logger.Level.WARN, "serving a file to a cast device failed", e)
        }
    }

    /** A source of unknown length: no ranges, and chunks unless the device speaks HTTP/1.0, which reads to the close. */
    private fun serveWhole(out: OutputStream, head: Boolean, source: LocalMediaSource, mime: String, chunked: Boolean) {
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: $mime\r\n")
            if (chunked) append("Transfer-Encoding: chunked\r\n")
            append("Accept-Ranges: none\r\n")
            append("transferMode.dlna.org: Streaming\r\n")
            append("contentFeatures.dlna.org: DLNA.ORG_OP=00;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.ISO_8859_1))
        if (!head) {
            source.open(0).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (n == 0) continue
                    if (chunked) out.write("${n.toString(16)}\r\n".toByteArray(Charsets.ISO_8859_1))
                    out.write(buffer, 0, n)
                    if (chunked) out.write(CRLF)
                }
            }
            if (chunked) out.write("0\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
        }
        out.flush()
    }

    private fun serveRange(out: OutputStream, head: Boolean, source: LocalMediaSource, length: Long, mime: String, range: String?) {
        val match = range?.let { Regex("""bytes=(\d*)-(\d*)""").find(it) }
        var start = 0L
        var end = length - 1
        if (match != null) {
            val a = match.groupValues[1].toLongOrNull()
            val b = match.groupValues[2].toLongOrNull()
            if (a != null) {
                start = a
                if (b != null) end = minOf(b, length - 1)
            } else if (b != null) {
                start = maxOf(0, length - b)
            }
            if (start >= length || start > end) {
                return respond(out, "416 Range Not Satisfiable", "Content-Range: bytes */$length\r\n")
            }
        }
        val count = end - start + 1
        val header = buildString {
            append(if (match != null) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            append("Content-Type: $mime\r\n")
            append("Content-Length: $count\r\n")
            append("Accept-Ranges: bytes\r\n")
            if (match != null) append("Content-Range: bytes $start-$end/$length\r\n")
            append("transferMode.dlna.org: Streaming\r\n")
            append("contentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.ISO_8859_1))
        if (!head) {
            source.open(start).use { input ->
                val buffer = ByteArray(64 * 1024)
                var left = count
                while (left > 0) {
                    val n = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    left -= n
                }
            }
        }
        out.flush()
    }

    private fun respond(out: OutputStream, status: String, extra: String = "") {
        out.write("HTTP/1.1 $status\r\n${extra}Content-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
        out.flush()
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length > 8192) throw IOException("request line too long")
            sb.append(c.toChar())
        }
    }

    /** An http(s) stream relayed by byte ranges, or whole when its server gives no total length. */
    private fun remoteSource(url: String): LocalMediaSource {
        val probe = rangeRequest(url, 0)
        val (length, type) = try {
            val total = probe.getHeaderField("Content-Range")?.substringAfterLast('/')?.trim()?.toLongOrNull()
                ?: probe.contentLengthLong.takeIf { probe.responseCode == 200 && it >= 0 }
            total to probe.contentType?.substringBefore(';')?.trim()
        } finally {
            probe.disconnect()
        }
        return LocalMediaSource(length, type) { offset ->
            val c = rangeRequest(url, offset)
            if (offset > 0 && c.responseCode != 206) {
                c.disconnect()
                throw IOException("the server ignored a range request (HTTP ${c.responseCode})")
            }
            c.inputStream
        }
    }

    private fun rangeRequest(url: String, offset: Long): HttpURLConnection =
        (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("Range", "bytes=$offset-")
            HostCredentials.authorizationFor(url)?.let { setRequestProperty("Authorization", it) }
            if (responseCode !in 200..299) {
                val code = responseCode
                disconnect()
                throw IOException("the stream answered HTTP $code")
            }
        }

    private companion object {
        const val MAX_PUBLISHED = 500
        const val MAX_CLIENTS = 16
        const val MAX_HEADERS = 64
        val CRLF = "\r\n".toByteArray(Charsets.ISO_8859_1)
    }
}

/** The address of the interface that routes to [host]; a UDP connect sends nothing. */
internal fun localAddressToward(host: String): InetAddress = DatagramSocket().use { socket ->
    socket.connect(InetAddress.getByName(host), 9)
    socket.localAddress
}
