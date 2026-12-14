package io.sonora.feature.tags.reader

import io.sonora.core.spi.tags.EmbeddedPicture
import io.sonora.core.spi.tags.FileTags

internal suspend fun flac(file: Chunks, start: Long): FileTags {
    val fields = HashMap<String, String>()
    var picture: EmbeddedPicture? = null
    var duration: Long? = null
    var pos = start + 4
    var last = false
    var blocks = 0
    while (!last && blocks++ < FLAC_BLOCKS_MAX) {
        val h = file.bytes(pos, 4)
        if (h.size < 4) break
        last = h[0].toInt() and 0x80 != 0
        val type = h[0].toInt() and 0x7F
        val length = be24(h, 1)
        val body = pos + 4
        when (type) {
            0 -> {
                val s = file.bytes(body, 18)
                if (s.size == 18) {
                    val rate = ((s[10].toInt() and 0xFF) shl 12) or ((s[11].toInt() and 0xFF) shl 4) or ((s[12].toInt() and 0xF0) shr 4)
                    val total = ((s[13].toLong() and 0x0F) shl 32) or (be32(s, 14))
                    if (rate > 0 && total > 0) duration = total * 1000 / rate
                }
            }
            4 -> if (length <= COMMENT_MAX) vorbisComments(file.bytes(body, length), 0, fields)
            6 -> if (picture == null) picture = flacPicture(file, body)
        }
        pos = body + length
    }
    return tagsOf(fields, duration, picture)
}

internal suspend fun flacPicture(file: Chunks, body: Long): EmbeddedPicture? {
    val h = file.bytes(body, PICTURE_HEADER_MAX)
    if (h.size < 8) return null
    val mimeLength = be32(h, 4).toInt()
    val mime = h.ascii(8, mimeLength)
    val descAt = 8 + mimeLength
    if (descAt + 4 > h.size) return null
    val descLength = be32(h, descAt).toInt()
    val dataAt = descAt + 4 + descLength + 16
    if (dataAt + 4 > h.size) return null
    val length = be32(h, dataAt).toInt()
    return EmbeddedPicture(body + dataAt + 4, length, mime.ifBlank { null })
}

internal fun vorbisComments(b: ByteArray, at: Int, fields: MutableMap<String, String>) {
    var i = at
    if (i + 4 > b.size) return
    i += 4 + le32(b, i).toInt()
    if (i + 4 > b.size) return
    val count = le32(b, i).toInt()
    i += 4
    repeat(count) {
        if (i + 4 > b.size) return
        val length = le32(b, i).toInt()
        i += 4
        if (length < 0 || i + length > b.size) return
        val entry = b.decodeToString(i, i + length)
        i += length
        val eq = entry.indexOf('=')
        if (eq > 0) {
            val key = entry.substring(0, eq).uppercase()
            val value = entry.substring(eq + 1)
            fields[key] = fields[key]?.let { if (key in MULTI_KEYS) "$it, $value" else it } ?: value
        }
    }
}

internal suspend fun ogg(file: Chunks, size: Long): FileTags {
    val packets = oggPackets(file.bytes(0, OGG_HEAD), 2)
    val first = packets.getOrNull(0) ?: return FileTags()
    val fields = HashMap<String, String>()
    val opus = first.startsWith("OpusHead")
    val rate = if (opus) 48000 else le32(first, 12).toInt()
    val preSkip = if (opus) le16(first, 10) else 0
    packets.getOrNull(1)?.let { tags ->
        when {
            tags.startsWith("OpusTags") -> vorbisComments(tags, 8, fields)
            tags.size > 7 && tags[0].toInt() == 3 -> vorbisComments(tags, 7, fields)
        }
    }
    val tail = file.bytes((size - OGG_TAIL).coerceAtLeast(0), OGG_TAIL)
    var last = -1
    var i = 0
    while (i + 14 <= tail.size) {
        if (tail[i].toInt() == 'O'.code && tail.ascii(i, 4) == "OggS") last = i
        i++
    }
    val duration = if (last >= 0 && rate > 0) {
        val granule = le64(tail, last + 6)
        if (granule > preSkip) (granule - preSkip) * 1000 / rate else null
    } else {
        null
    }
    return tagsOf(fields, duration, null)
}

internal fun oggPackets(b: ByteArray, want: Int): List<ByteArray> {
    val packets = ArrayList<ByteArray>()
    var current = ArrayList<Byte>()
    var i = 0
    while (i + 27 <= b.size && packets.size < want) {
        if (b.ascii(i, 4) != "OggS") break
        val segments = b[i + 26].toInt() and 0xFF
        if (i + 27 + segments > b.size) break
        var data = i + 27 + segments
        for (s in 0 until segments) {
            val length = b[i + 27 + s].toInt() and 0xFF
            if (data + length > b.size) return packets
            for (k in data until data + length) current.add(b[k])
            data += length
            if (length < 255) {
                packets.add(current.toByteArray())
                current = ArrayList()
                if (packets.size >= want) return packets
            }
        }
        i = data
    }
    return packets
}
