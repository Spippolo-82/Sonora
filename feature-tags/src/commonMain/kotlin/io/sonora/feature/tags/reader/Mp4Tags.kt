package io.sonora.feature.tags.reader

import io.sonora.core.spi.tags.EmbeddedPicture
import io.sonora.core.spi.tags.FileTags

internal suspend fun mp4(file: Chunks, size: Long): FileTags {
    val fields = HashMap<String, String>()
    var picture: EmbeddedPicture? = null
    var duration: Long? = null

    suspend fun walk(from: Long, to: Long, depth: Int, items: Boolean) {
        var pos = from
        while (pos + 8 <= to && depth < 8) {
            val h = file.bytes(pos, 16)
            if (h.size < 8) return
            var atomSize = be32(h, 0)
            val type = h.ascii(4, 4)
            var header = 8
            if (atomSize == 1L && h.size >= 16) {
                atomSize = be64(h, 8)
                header = 16
            } else if (atomSize == 0L) {
                atomSize = to - pos
            }
            if (atomSize < header) return
            val body = pos + header
            val end = pos + atomSize
            when {
                items && type == "covr" -> if (picture == null) picture = mp4Picture(file, body)
                items -> if (atomSize <= COMMENT_MAX) mp4Item(file, type, body, end)?.let { (key, value) -> fields.putIfAbsent(key, value) }
                type == "moov" || type == "udta" -> walk(body, end, depth + 1, false)
                type == "meta" -> walk(body + 4, end, depth + 1, false)
                type == "ilst" -> walk(body, end, depth + 1, true)
                type == "mvhd" -> {
                    val m = file.bytes(body, 32)
                    val v1 = m.isNotEmpty() && m[0].toInt() == 1
                    val scale = be32(m, if (v1) 20 else 12)
                    val length = if (v1) be64(m, 24) else be32(m, 16)
                    if (scale > 0) duration = length * 1000 / scale
                }
            }
            pos = end
        }
    }
    walk(0, size, 0, false)
    return tagsOf(fields, duration, picture)
}

internal suspend fun mp4Picture(file: Chunks, body: Long): EmbeddedPicture? {
    val h = file.bytes(body, 16)
    if (h.size < 16 || h.ascii(4, 4) != "data") return null
    val dataSize = be32(h, 0)
    val mime = when (be32(h, 8) and 0xFFFFFF) {
        14L -> "image/png"
        else -> "image/jpeg"
    }
    return EmbeddedPicture(body + 16, (dataSize - 16).toInt(), mime)
}

internal suspend fun mp4Item(file: Chunks, type: String, body: Long, end: Long): Pair<String, String>? {
    val b = file.bytes(body, (end - body).toInt())
    var name: String? = null
    var i = 0
    var value: ByteArray? = null
    var flags = 0L
    while (i + 8 <= b.size) {
        val size = be32(b, i).toInt()
        if (size < 8 || i + size > b.size) break
        when (b.ascii(i + 4, 4)) {
            "name" -> name = b.decodeToString(i + 12, i + size)
            "data" -> {
                flags = be32(b, i + 8) and 0xFFFFFF
                value = b.copyOfRange(i + 16, i + size)
            }
        }
        i += size
    }
    val data = value ?: return null
    val key = if (type == "----") name?.uppercase() ?: return null else MP4_KEYS[type] ?: return null
    val text = when {
        type == "trkn" || type == "disk" -> if (data.size >= 4) be16(data, 2).toString() else return null
        type == "gnre" -> if (data.size >= 2) GENRES.getOrNull(be16(data, 0) - 1) ?: return null else return null
        flags == 1L || type == "----" -> data.decodeToString()
        else -> return null
    }
    return key to text
}
