package io.sonora.feature.connect.cast

import io.sonora.core.spi.cast.CastMedia
import io.sonora.core.spi.cast.CastState
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

internal const val SENDER = "sender-0"
internal const val RECEIVER = "receiver-0"
internal const val CONNECTION = "urn:x-cast:com.google.cast.tp.connection"
internal const val HEARTBEAT = "urn:x-cast:com.google.cast.tp.heartbeat"
internal const val RECEIVER_NS = "urn:x-cast:com.google.cast.receiver"
internal const val MEDIA = "urn:x-cast:com.google.cast.media"
internal const val MDX = "urn:x-cast:com.google.youtube.mdx"

/** What Google's own senders send on CONNECT; some devices ignore a bare one. */
internal fun connectPayload() = buildJsonObject {
    put("type", "CONNECT")
    putJsonObject("origin") {}
    put("userAgent", "Sonora")
    putJsonObject("senderInfo") {
        put("sdkType", 2)
        put("version", "15.605.1.3")
        put("browserVersion", "44.0.2403.30")
        put("platform", 4)
        put("systemVersion", "Macintosh; Intel Mac OS X10_10_3")
        put("connectionType", 1)
    }
}

/** The receiver app [id] as a RECEIVER_STATUS lists it, or null when it does not. */
internal fun JsonObject.app(id: String?): JsonObject? = ((this["status"] as? JsonObject)?.get("applications") as? JsonArray)
    ?.mapNotNull { it as? JsonObject }?.firstOrNull { it.string("appId") == id }

internal fun JsonObjectBuilder.loadRequest(media: CastMedia, startMs: Long, play: Boolean) {
    put("type", "LOAD")
    put("autoplay", play)
    put("currentTime", startMs / 1000.0)
    putJsonObject("media") {
        put("contentId", media.url)
        put("contentUrl", media.url)
        put("streamType", "BUFFERED")
        put("contentType", media.mimeType)
        media.durationMs?.let { put("duration", it / 1000.0) }
        putJsonObject("metadata") {
            put("metadataType", 3)
            put("title", media.title)
            if (media.artist.isNotEmpty()) put("artist", media.artist)
            if (media.album.isNotEmpty()) put("albumName", media.album)
            media.artUrl?.let { url -> put("images", buildJsonArray { add(buildJsonObject { put("url", url) }) }) }
        }
    }
}

/** The state a MEDIA_STATUS entry reports. */
internal fun mediaState(status: JsonObject): CastState = when (status.string("playerState")) {
    "PLAYING" -> CastState.Playing
    "BUFFERING", "LOADING" -> CastState.Buffering
    "PAUSED" -> CastState.Paused
    else -> when (status.string("idleReason")) {
        "FINISHED" -> CastState.Ended
        "ERROR" -> CastState.Failed
        else -> CastState.Idle
    }
}

internal object TrustAnyCertificate : X509TrustManager {
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

internal class CastMessage(val source: String, val destination: String, val namespace: String, val payload: String)

/** CastMessage protobuf: version, source, destination, namespace, payload type STRING, utf8 payload. */
internal fun encode(source: String, destination: String, namespace: String, payload: String): ByteArray {
    val out = ByteArrayOutputStream()
    fun varint(value: Long) {
        var v = value
        while (v >= 0x80) {
            out.write(((v and 0x7f) or 0x80).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
    }
    fun string(field: Int, value: String) {
        val bytes = value.toByteArray()
        varint((field shl 3 or 2).toLong())
        varint(bytes.size.toLong())
        out.write(bytes)
    }
    varint(1 shl 3)
    varint(0)
    string(2, source)
    string(3, destination)
    string(4, namespace)
    varint(5 shl 3)
    varint(0)
    string(6, payload)
    return out.toByteArray()
}

internal fun decode(frame: ByteArray): CastMessage {
    var at = 0
    fun varint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            if (at >= frame.size) throw IOException("truncated cast frame")
            val b = frame[at++].toInt()
            result = result or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
        }
    }
    val strings = mutableMapOf<Int, String>()
    while (at < frame.size) {
        val key = varint().toInt()
        when (key and 7) {
            0 -> varint()
            1 -> at += 8
            2 -> {
                val n = varint().toInt()
                if (n < 0 || at + n > frame.size) throw IOException("truncated cast frame")
                strings[key ushr 3] = String(frame, at, n)
                at += n
            }
            5 -> at += 4
            else -> throw IOException("unknown wire type in a cast frame")
        }
    }
    return CastMessage(strings[2].orEmpty(), strings[3].orEmpty(), strings[4].orEmpty(), strings[6].orEmpty())
}

internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

internal fun JsonObject.double(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
