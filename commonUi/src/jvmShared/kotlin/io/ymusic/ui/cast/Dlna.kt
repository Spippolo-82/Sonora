package io.ymusic.ui.cast

import kmpcommon.log.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import projectcommon.error.TechnicalException
import projectcommon.xml.XmlElement
import projectcommon.xml.parseXml
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL

/** A UPnP media renderer: its AVTransport control URL, and RenderingControl's when it has one. */
internal class DlnaRenderer(val device: CastDevice, val avTransport: String, val renderingControl: String?)

/** SSDP search for UPnP renderers; descriptions are fetched once per location. */
internal class DlnaDiscovery(private val log: Logger?) {
    private val known = mutableMapOf<String, DlnaRenderer?>()

    fun scan(timeoutMs: Int): List<DlnaRenderer> {
        val locations = mutableSetOf<String>()
        DatagramSocket().use { socket ->
            socket.soTimeout = 400
            val search = (
                "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\n" +
                    "ST: urn:schemas-upnp-org:service:AVTransport:1\r\n\r\n"
                ).toByteArray()
            val group = InetAddress.getByName("239.255.255.250")
            repeat(2) { socket.send(DatagramPacket(search, search.size, group, 1900)) }
            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(4096)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (e: SocketTimeoutException) {
                    continue
                }
                String(packet.data, 0, packet.length).lineSequence()
                    .firstOrNull { it.startsWith("location:", ignoreCase = true) }
                    ?.substringAfter(':')?.trim()?.let(locations::add)
            }
        }
        if (known.size > MAX_KNOWN) known.clear()
        return locations.mapNotNull { location ->
            if (location in known) return@mapNotNull known[location]
            try {
                describe(location).also { known[location] = it }
            } catch (e: IOException) {
                log?.log(Logger.Level.INFO, "reading a UPnP device's description failed", e)
                null
            }
        }
    }

    /** Null when [location] is not a renderer with AVTransport. Throws when it cannot be read. */
    private fun describe(location: String): DlnaRenderer? {
        if (!onLocalNetwork(location)) throw IOException("a UPnP description outside the local network: $location")
        val root = parseXml(httpGet(location)).child("root") ?: return null
        val base = root.childText("URLBase") ?: location
        val device = findRenderer(root.child("device") ?: return null) ?: return null
        val services = device.child("serviceList")?.all("service").orEmpty()
        fun control(type: String) = services.firstOrNull { it.childText("serviceType")?.contains(type) == true }
            ?.childText("controlURL")?.let { URI(base).resolve(it).toString() }?.takeIf(::onLocalNetwork)
        val av = control(":AVTransport:") ?: return null
        val udn = device.childText("UDN") ?: location
        val name = device.childText("friendlyName") ?: URL(location).host
        return DlnaRenderer(CastDevice("dlna:$udn", name, CastKind.Dlna, URL(location).host), av, control(":RenderingControl:"))
    }

    private fun findRenderer(device: XmlElement): XmlElement? {
        val services = device.child("serviceList")?.all("service").orEmpty()
        if (services.any { it.childText("serviceType")?.contains(":AVTransport:") == true }) return device
        return device.child("deviceList")?.all("device").orEmpty().firstNotNullOfOrNull(::findRenderer)
    }

    /** A renderer names itself by an address of the local network; anything else is not asked. */
    private fun onLocalNetwork(url: String): Boolean {
        val address = try {
            val uri = URI(url)
            if (!uri.scheme.equals("http", ignoreCase = true)) return false
            InetAddress.getByName(uri.host ?: return false)
        } catch (e: java.net.URISyntaxException) {
            log?.log(Logger.Level.INFO, "a UPnP device gave an unreadable address", e)
            return false
        } catch (e: IOException) {
            log?.log(Logger.Level.INFO, "a UPnP device gave an address that does not resolve", e)
            return false
        }
        val bytes = address.address
        val carrierNat = bytes.size == 4 && bytes[0].toInt() == 100 && bytes[1].toInt() and 0xc0 == 0x40
        return address.isSiteLocalAddress || address.isLinkLocalAddress || carrierNat || (bytes.size == 16 && bytes[0].toInt() and 0xfe == 0xfc)
    }

    private companion object {
        const val MAX_KNOWN = 256
    }
}

internal class DlnaSession(private val renderer: DlnaRenderer, private val log: Logger?) : CastSession {
    override val device: CastDevice get() = renderer.device

    private var everPlayed = false
    private var linesUp = true

    override suspend fun load(media: CastMedia, startMs: Long, play: Boolean) {
        try {
            av("Stop")
        } catch (e: TechnicalException) {
            log?.log(Logger.Level.DEBUG, "the renderer refused Stop before a load; it may hold no media", e)
        }
        av("SetAVTransportURI", "CurrentURI" to media.url, "CurrentURIMetaData" to didl(media))
        everPlayed = false
        if (play || startMs > 0) av("Play", "Speed" to "1")
        if (startMs > 0) {
            waitForTransport()
            seek(startMs)
        }
        if (!play && startMs > 0) av("Pause")
    }

    override suspend fun preload(media: CastMedia?): Boolean {
        if (!linesUp) return false
        try {
            av("SetNextAVTransportURI", "NextURI" to media?.url.orEmpty(), "NextURIMetaData" to media?.let(::didl).orEmpty())
        } catch (e: TechnicalException) {
            log?.log(Logger.Level.INFO, "the renderer takes no next item; its items will follow one by one", e)
            linesUp = false
        }
        return linesUp
    }

    override suspend fun play() {
        av("Play", "Speed" to "1")
    }

    override suspend fun pause() {
        av("Pause")
    }

    override suspend fun seek(positionMs: Long) {
        av("Seek", "Unit" to "REL_TIME", "Target" to clock(positionMs))
    }

    override suspend fun setVolume(level: Float) {
        val rc = renderer.renderingControl ?: return
        soap(rc, RENDERING, "SetVolume", listOf("InstanceID" to "0", "Channel" to "Master", "DesiredVolume" to "${(level * 100).toInt()}"))
    }

    override suspend fun status(): CastStatus {
        val transport = av("GetTransportInfo").childText("CurrentTransportState").orEmpty()
        val position = av("GetPositionInfo")
        val volume = renderer.renderingControl?.let { rc ->
            soap(rc, RENDERING, "GetVolume", listOf("InstanceID" to "0", "Channel" to "Master"))
                .childText("CurrentVolume")?.toIntOrNull()?.let { it / 100f }
        }
        val state = when (transport) {
            "PLAYING" -> CastState.Playing.also { everPlayed = true }
            "PAUSED_PLAYBACK", "PAUSED_RECORDING" -> CastState.Paused
            "TRANSITIONING" -> CastState.Buffering
            "STOPPED" -> if (everPlayed) CastState.Ended else CastState.Idle
            else -> CastState.Idle
        }
        return CastStatus(
            state,
            position.childText("RelTime")?.let(::parseClock) ?: 0L,
            position.childText("TrackDuration")?.let(::parseClock) ?: 0L,
            volume,
            position.childText("TrackURI")?.takeIf { it.isNotBlank() },
        )
    }

    override suspend fun close() {
        av("Stop")
    }

    override suspend fun leave() = Unit

    private suspend fun waitForTransport() {
        repeat(20) {
            val state = av("GetTransportInfo").childText("CurrentTransportState")
            if (state == "PLAYING" || state == "PAUSED_PLAYBACK") return
            delay(250)
        }
    }

    private suspend fun av(action: String, vararg args: Pair<String, String>): XmlElement =
        soap(renderer.avTransport, AV_TRANSPORT, action, listOf("InstanceID" to "0") + args)

    private suspend fun soap(url: String, service: String, action: String, args: List<Pair<String, String>>): XmlElement =
        withContext(Dispatchers.IO) {
            val body = buildString {
                append("""<?xml version="1.0" encoding="utf-8"?>""")
                append("""<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">""")
                append("""<s:Body><u:$action xmlns:u="$service">""")
                args.forEach { (k, v) -> append("<$k>").append(escapeXml(v)).append("</$k>") }
                append("</u:$action></s:Body></s:Envelope>")
            }
            val connection = URL(url).openConnection() as HttpURLConnection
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

    private companion object {
        const val AV_TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:1"
        const val RENDERING = "urn:schemas-upnp-org:service:RenderingControl:1"
    }
}

private fun didl(media: CastMedia): String = buildString {
    append("""<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" """)
    append("""xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1">""")
    append("<dc:title>").append(escapeXml(media.title)).append("</dc:title>")
    if (media.artist.isNotEmpty()) append("<upnp:artist>").append(escapeXml(media.artist)).append("</upnp:artist>")
    if (media.album.isNotEmpty()) append("<upnp:album>").append(escapeXml(media.album)).append("</upnp:album>")
    media.artUrl?.let { append("<upnp:albumArtURI>").append(escapeXml(it)).append("</upnp:albumArtURI>") }
    append("<upnp:class>object.item.audioItem.musicTrack</upnp:class>")
    append("""<res protocolInfo="http-get:*:${media.mimeType}:*"""")
    media.durationMs?.let { append(""" duration="${clock(it)}.000"""") }
    append(">").append(escapeXml(media.url)).append("</res></item></DIDL-Lite>")
}

internal fun escapeXml(text: String): String =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

private fun clock(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}

private fun parseClock(text: String): Long? {
    if (text == "NOT_IMPLEMENTED") return null
    val parts = text.substringBefore('.').split(':').map { it.toLongOrNull() ?: return null }
    return parts.fold(0L) { acc, p -> acc * 60 + p } * 1000
}

internal fun httpGet(url: String): String {
    val connection = URL(url).openConnection() as? HttpURLConnection ?: throw IOException("not an http address: $url")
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
