package io.ymusic.ui.cast

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import projectcommon.error.TechnicalException
import projectcommon.xml.XmlElement
import projectcommon.xml.parseXml
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL

/** Calls [action] of the UPnP [service] at control address [url] and returns its response element. */
internal suspend fun upnp(url: String, service: String, action: String, args: List<Pair<String, String>>): XmlElement =
    withContext(Dispatchers.IO) {
        val body = buildString {
            append("""<?xml version="1.0" encoding="utf-8"?>""")
            append("""<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">""")
            append("""<s:Body><u:$action xmlns:u="$service">""")
            args.forEach { (k, v) -> append("<$k>").append(escapeXml(v)).append("</$k>") }
            append("</u:$action></s:Body></s:Envelope>")
        }
        val connection = httpUrl(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 5_000
            connection.readTimeout = 10_000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            connection.setRequestProperty("SOAPACTION", "\"$service#$action\"")
            connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)?.use { String(it.readBytes()) }.orEmpty()
            if (code !in 200..299) {
                throw TechnicalException("E96001", "DLNA $action answered $code: ${text.take(300)}")
            }
            parseXml(text).children.firstOrNull { it.name.endsWith("Envelope") }
                ?.children?.firstOrNull { it.name.endsWith("Body") }
                ?.children?.firstOrNull()
                ?: XmlElement("empty", emptyMap())
        } finally {
            connection.disconnect()
        }
    }

internal fun escapeXml(text: String): String =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

/** Throws [IOException] when [url], which another device sent, is not an address. */
internal fun httpUrl(url: String): URL = try {
    URI(url).toURL()
} catch (e: URISyntaxException) {
    throw IOException("not an address: $url", e)
} catch (e: IllegalArgumentException) {
    throw IOException("not an address: $url", e)
}

internal fun httpGet(url: String): String {
    val connection = httpUrl(url).openConnection() as? HttpURLConnection ?: throw IOException("not an http address: $url")
    try {
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        connection.instanceFollowRedirects = false
        return connection.inputStream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > DESCRIPTION_MAX) throw IOException("a device description over $DESCRIPTION_MAX bytes")
            }
            String(out.toByteArray())
        }
    } finally {
        connection.disconnect()
    }
}

private const val DESCRIPTION_MAX = 1024 * 1024
