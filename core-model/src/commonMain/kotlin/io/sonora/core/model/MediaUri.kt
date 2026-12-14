package io.sonora.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * The address of one entity of one source instance: `sonora://<sourceType>/<instanceId>/<entityType>/<entityId>`.
 *
 * Only the canonical spelling parses (segments percent-encoded by [toString]), so two equal URIs
 * always have the same string form and the string can be used as a key.
 */
@Serializable(with = MediaUriSerializer::class)
data class MediaUri(
    val sourceType: String,
    val instanceId: String,
    val entityType: MediaEntityType,
    val entityId: String,
) {
    init {
        require(isSourceType(sourceType)) { "invalid source type" }
        require(instanceId.isNotEmpty()) { "empty instance id" }
        require(entityId.isNotEmpty()) { "empty entity id" }
    }

    override fun toString(): String =
        "$SCHEME://$sourceType/${encodeSegment(instanceId)}/${entityType.wire}/${encodeSegment(entityId)}"

    companion object {
        const val SCHEME = "sonora"
        private const val PREFIX = "$SCHEME://"

        fun parse(value: String): MediaUri? {
            if (!value.startsWith(PREFIX)) return null
            val parts = value.substring(PREFIX.length).split('/')
            if (parts.size != 4) return null
            val (sourceType, rawInstance, rawType, rawEntity) = parts
            if (!isSourceType(sourceType)) return null
            val entityType = MediaEntityType.fromWire(rawType) ?: return null
            val instanceId = decodeSegment(rawInstance) ?: return null
            val entityId = decodeSegment(rawEntity) ?: return null
            return MediaUri(sourceType, instanceId, entityType, entityId)
        }

        fun isSourceType(value: String): Boolean =
            value.isNotEmpty() && value.first() in 'a'..'z' && value.all { it in 'a'..'z' || it in '0'..'9' || it == '-' }
    }
}

enum class MediaEntityType(val wire: String) {
    Track("track"),
    Album("album"),
    Artist("artist"),
    Playlist("playlist"),
    ;

    companion object {
        fun fromWire(wire: String): MediaEntityType? = entries.firstOrNull { it.wire == wire }
    }
}

private const val HEX = "0123456789ABCDEF"

private fun isUnreserved(c: Char): Boolean =
    c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '.' || c == '_' || c == '~'

internal fun encodeSegment(value: String): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val c = (byte.toInt() and 0xFF).toChar()
        if (c.code < 0x80 && isUnreserved(c)) {
            append(c)
        } else {
            val b = byte.toInt() and 0xFF
            append('%').append(HEX[b shr 4]).append(HEX[b and 0xF])
        }
    }
}

/** Null unless [raw] is non-empty and exactly what [encodeSegment] makes of its decoded text. */
internal fun decodeSegment(raw: String): String? {
    if (raw.isEmpty()) return null
    val bytes = ByteArray(raw.length)
    var size = 0
    var i = 0
    while (i < raw.length) {
        val c = raw[i]
        if (c == '%') {
            if (i + 2 >= raw.length) return null
            val hi = HEX.indexOf(raw[i + 1])
            val lo = HEX.indexOf(raw[i + 2])
            if (hi < 0 || lo < 0) return null
            bytes[size++] = ((hi shl 4) or lo).toByte()
            i += 3
        } else {
            if (!isUnreserved(c)) return null
            bytes[size++] = c.code.toByte()
            i++
        }
    }
    val decoded = bytes.decodeToString(0, size)
    return decoded.takeIf { encodeSegment(it) == raw }
}

object MediaUriSerializer : KSerializer<MediaUri> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("io.sonora.core.model.MediaUri", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: MediaUri) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): MediaUri {
        val raw = decoder.decodeString()
        return MediaUri.parse(raw) ?: throw SerializationException("not a canonical sonora media uri")
    }
}
