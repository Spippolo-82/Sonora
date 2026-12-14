package io.ymusic.ui.files

import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAuthException
import kmpcommon.io.writeAll
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.MediaTypeX.toMediaType
import kmphttp.RequestBodyX.asRequestBody
import kmphttp.RequestBodyX.toRequestBody
import kmphttp.RequestBuilder
import kmphttp.asyncSource
import kmphttp.byteString
import kmphttp.utf8String
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use
import projectcommon.net.HostCredentials

/** A WebDAV folder (Nextcloud, ownCloud, a NAS, Apache or nginx) as the account's address, signed in with HTTP Basic. */
class WebDavFolder(account: ServerAccount, private val http: KmpHttpClient) : RemoteFolder {
    private val root = account.baseUrl.trimEnd('/')
    private val rootPath = decode(urlPath(root)).trimEnd('/')

    init {
        if (account.username.isNotEmpty()) HostCredentials.putBasic(root, account.username, account.password)
    }

    override fun close() = HostCredentials.remove(root)

    override fun url(path: String): String =
        if (path.isEmpty()) root else root + "/" + path.split('/').joinToString("/") { encodeSegment(it) }

    override fun pathOf(url: String): String? =
        if (url.startsWith("$root/")) decode(url.removePrefix("$root/").substringBefore('#').substringBefore('?')) else null

    override suspend fun list(path: String): List<RemoteEntry> {
        val target = url(path) + "/"
        val request = RequestBuilder().url(target)
            .header("Depth", "1")
            .method("PROPFIND", PROPFIND_BODY.toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .build()
        val (code, text) = withContext(Dispatchers.IO) { http.execute(request).use { it.code to it.body.utf8String() } }
        if (code == 401 || code == 403) throw ServerAuthException()
        if (code != 207 && code !in 200..299) throw HttpStatusException(code)
        val own = (rootPath + "/" + path).trimEnd('/')
        return parseMultistatus(text).mapNotNull { r ->
            val full = decode(urlPath(r.href)).trimEnd('/')
            if (full == own || !full.startsWith("$rootPath/")) return@mapNotNull null
            val relative = full.removePrefix("$rootPath/")
            RemoteEntry(relative, relative.substringAfterLast('/'), r.folder, r.size, r.modified)
        }
    }

    override suspend fun stat(path: String): RemoteStat {
        val request = RequestBuilder().url(url(path))
            .header("Depth", "0")
            .method("PROPFIND", STAT_BODY.toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .build()
        val (code, text) = withContext(Dispatchers.IO) { http.execute(request).use { it.code to it.body.utf8String() } }
        if (code == 401) throw ServerAuthException()
        if (code != 207 && code !in 200..299) throw HttpStatusException(code)
        val r = parseMultistatus(text).firstOrNull() ?: throw HttpStatusException(code)
        return RemoteStat(r.size, r.modified, r.etag, r.permissions?.let { if (r.folder) 'C' in it else 'W' in it })
    }

    override suspend fun download(path: String, target: Path, fileSystem: FileSystem) {
        val request = RequestBuilder().url(url(path)).get().build()
        withContext(Dispatchers.IO) {
            http.execute(request).use { response ->
                check(response.code, "download")
                fileSystem.sink(target).buffer().use { sink ->
                    sink.writeAll(response.body.asyncSource())
                    sink.flush()
                }
            }
        }
    }

    override suspend fun upload(path: String, source: Path, fileSystem: FileSystem) {
        val request = RequestBuilder().url(url(path))
            .put(source.asRequestBody(fileSystem, "application/octet-stream".toMediaType()))
            .build()
        withContext(Dispatchers.IO) { http.execute(request).use { check(it.code, "upload") } }
    }

    override suspend fun move(from: String, to: String) {
        val request = RequestBuilder().url(url(from))
            .header("Destination", url(to))
            .header("Overwrite", "T")
            .method("MOVE", null)
            .build()
        withContext(Dispatchers.IO) { http.execute(request).use { check(it.code, "move") } }
    }

    override suspend fun delete(path: String) {
        val request = RequestBuilder().url(url(path)).method("DELETE", null).build()
        withContext(Dispatchers.IO) { http.execute(request).use { if (it.code != 404) check(it.code, "delete") } }
    }

    private fun check(code: Int, what: String) {
        when {
            code in 200..299 -> Unit
            code == 401 -> throw ServerAuthException()
            code == 403 || code == 405 || code == 423 -> throw RemoteDeniedException("webdav $what: HTTP $code")
            code == 412 -> throw RemoteChangedException("webdav $what: HTTP $code")
            else -> throw HttpStatusException(code)
        }
    }

    override suspend fun read(path: String, offset: Long, length: Int): ByteArray {
        val request = RequestBuilder().url(url(path)).header("Range", "bytes=$offset-${offset + length - 1}").get().build()
        return withContext(Dispatchers.IO) {
            http.execute(request).use { response ->
                when (response.code) {
                    206 -> response.body.byteString().toByteArray()
                    200 -> response.body.byteString().toByteArray().let { all ->
                        all.copyOfRange(minOf(offset, all.size.toLong()).toInt(), minOf(offset + length, all.size.toLong()).toInt())
                    }
                    416 -> ByteArray(0)
                    401, 403 -> throw ServerAuthException()
                    else -> throw HttpStatusException(response.code)
                }
            }
        }
    }

    internal data class DavResponse(
        val href: String,
        val folder: Boolean,
        val size: Long,
        val modified: Long,
        val etag: String? = null,
        val permissions: String? = null,
    )

    internal companion object {
        private const val PROPFIND_BODY =
            """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""

        private const val STAT_BODY =
            """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:" xmlns:oc="http://owncloud.org/ns"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/><d:getetag/><oc:permissions/></d:prop></d:propfind>"""

        private val RESPONSE = Regex("""<(?:[\w.-]+:)?response\b[^>]*>(.*?)</(?:[\w.-]+:)?response>""", RegexOption.DOT_MATCHES_ALL)
        private fun element(name: String) = Regex("""<(?:[\w.-]+:)?$name\b[^>]*>(.*?)</(?:[\w.-]+:)?$name>""", RegexOption.DOT_MATCHES_ALL)
        private val HREF = element("href")
        private val LENGTH = element("getcontentlength")
        private val MODIFIED = element("getlastmodified")
        private val COLLECTION = Regex("""<(?:[\w.-]+:)?collection\b""")
        private val PROPSTAT = element("propstat")
        private val ETAG = element("getetag")
        private val PERMISSIONS = element("permissions")
        private val STATUS = element("status")

        fun parseMultistatus(xml: String): List<DavResponse> = RESPONSE.findAll(xml).mapNotNull { m ->
            val body = m.groupValues[1]
            val href = HREF.find(body)?.groupValues?.get(1)?.trim()?.let(::unescapeXml) ?: return@mapNotNull null
            val ok = PROPSTAT.findAll(body).map { it.groupValues[1] }
                .filter { STATUS.find(it)?.groupValues?.get(1)?.contains(" 200") != false }
                .joinToString("")
                .ifEmpty { body }
            DavResponse(
                href = href,
                folder = COLLECTION.containsMatchIn(ok),
                size = LENGTH.find(ok)?.groupValues?.get(1)?.trim()?.toLongOrNull() ?: 0,
                modified = MODIFIED.find(ok)?.groupValues?.get(1)?.trim()?.let(::httpDate) ?: 0,
                etag = ETAG.find(ok)?.groupValues?.get(1)?.trim()?.let(::unescapeXml)?.takeIf { it.isNotEmpty() },
                permissions = PERMISSIONS.find(ok)?.groupValues?.get(1)?.trim(),
            )
        }.toList()

        fun urlPath(url: String): String {
            val afterScheme = url.substringAfter("://", "")
            return if (afterScheme.isEmpty()) url.substringBefore('?') else "/" + afterScheme.substringAfter('/', "").substringBefore('?')
        }

        fun decode(text: String): String {
            if ('%' !in text) return text
            val out = ArrayList<Byte>(text.length)
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '%' && i + 2 <= text.lastIndex) {
                    val v = text.substring(i + 1, i + 3).toIntOrNull(16)
                    if (v != null) {
                        out.add(v.toByte())
                        i += 3
                        continue
                    }
                }
                c.toString().encodeToByteArray().forEach(out::add)
                i++
            }
            return out.toByteArray().decodeToString()
        }

        fun encodeSegment(segment: String): String = buildString {
            for (b in segment.encodeToByteArray()) {
                val c = (b.toInt() and 0xFF).toChar()
                if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") {
                    append(c)
                } else {
                    append('%')
                    append(HEX[(b.toInt() shr 4) and 0xF])
                    append(HEX[b.toInt() and 0xF])
                }
            }
        }

        private const val HEX = "0123456789ABCDEF"

        private fun unescapeXml(text: String): String = text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
            .replace("&apos;", "'").replace("&amp;", "&")

        private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

        /** An RFC 1123 date ("Sun, 06 Nov 1994 08:49:37 GMT") in epoch ms; 0 when unreadable. */
        fun httpDate(text: String): Long {
            val parts = text.substringAfter(", ").trim().split(' ', ':')
            if (parts.size < 6) return 0
            val day = parts[0].toIntOrNull() ?: return 0
            val month = MONTHS.indexOf(parts[1]) + 1
            val year = parts[2].toIntOrNull() ?: return 0
            val h = parts[3].toIntOrNull() ?: return 0
            val m = parts[4].toIntOrNull() ?: return 0
            val s = parts[5].toIntOrNull() ?: return 0
            if (month == 0) return 0
            return (daysFromCivil(year, month, day) * 86_400L + h * 3600L + m * 60L + s) * 1000L
        }

        private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
            val y = if (month <= 2) year - 1 else year
            val era = (if (y >= 0) y else y - 399) / 400
            val yoe = y - era * 400
            val doy = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return era * 146_097L + doe - 719_468L
        }
    }
}
