package io.sonora.feature.tags.reader

import io.sonora.core.spi.tags.EmbeddedPicture
import io.sonora.core.spi.tags.FileTags

internal fun id3End(head: ByteArray): Long {
    val footer = if (head[5].toInt() and 0x10 != 0) 10 else 0
    return 10L + syncsafe(head, 6) + footer
}

internal suspend fun mp3(file: Chunks, size: Long, withLyrics: Boolean): FileTags {
    val head = file.bytes(0, 10)
    val fields = HashMap<String, String>()
    var picture: EmbeddedPicture? = null
    var lengthMs: Long? = null
    var audioStart = 0L
    if (head.startsWith("ID3")) {
        val version = head[3].toInt()
        val end = id3End(head)
        audioStart = end
        var pos = 10L
        if (head[5].toInt() and 0x40 != 0) {
            val ext = file.bytes(pos, 4)
            pos += if (version >= 4) syncsafe(ext, 0) else 4L + be32(ext, 0)
        }
        val headerSize = if (version == 2) 6 else 10
        while (pos + headerSize <= end) {
            val h = file.bytes(pos, headerSize)
            if (h.size < headerSize || h[0].toInt() == 0) break
            val id = h.ascii(0, if (version == 2) 3 else 4)
            val frameSize = when (version) {
                2 -> be24(h, 3).toLong()
                4 -> syncsafe(h, 4)
                else -> be32(h, 4)
            }
            if (frameSize <= 0 || pos + headerSize + frameSize > end) break
            val body = pos + headerSize
            when (id) {
                "APIC", "PIC" -> if (picture == null) picture = id3Picture(file, body, frameSize.toInt(), version == 2)
                "USLT", "ULT" -> if (withLyrics && frameSize <= TEXT_MAX && "LYRICS" !in fields) {
                    id3Lyrics(file.bytes(body, frameSize.toInt()))?.let { fields["LYRICS"] = it }
                }
                "TXXX", "TXX" -> {
                    val text = id3Text(file.bytes(body, frameSize.toInt().coerceAtMost(TEXT_MAX)))
                    val (key, value) = text.split('\u0000', limit = 2).let { it[0] to it.getOrNull(1).orEmpty() }
                    if (key.isNotBlank()) fields.putIfAbsent(key.uppercase(), value.trimEnd('\u0000'))
                }
                else -> if (id.startsWith("T") && frameSize <= TEXT_MAX) {
                    val key = ID3_KEYS[id]
                    val value = id3Text(file.bytes(body, frameSize.toInt())).split('\u0000').filter { it.isNotBlank() }
                    if (id == "TLEN" || id == "TLE") lengthMs = value.firstOrNull()?.trim()?.toLongOrNull()
                    if (key != null && value.isNotEmpty()) {
                        fields.putIfAbsent(key, if (key == "GENRE") value.joinToString("; ") { genreName(it) } else value.joinToString(", "))
                    }
                }
            }
            pos = body + frameSize
        }
    }
    val duration = mpegDuration(file, audioStart, size) ?: lengthMs
    return tagsOf(fields, duration, picture)
}

internal suspend fun id3Picture(file: Chunks, body: Long, size: Int, v22: Boolean): EmbeddedPicture? {
    val start = file.bytes(body, size.coerceAtMost(PICTURE_HEADER_MAX))
    if (start.isEmpty()) return null
    val encoding = start[0].toInt()
    var i = 1
    val mime: String
    if (v22) {
        mime = when (start.ascii(1, 3).uppercase()) {
            "PNG" -> "image/png"
            else -> "image/jpeg"
        }
        i = 4
    } else {
        val zero = start.indexOf(0, 1)
        if (zero < 0) return null
        mime = start.ascii(1, zero - 1)
        i = zero + 1
    }
    i += 1
    val wide = encoding == 1 || encoding == 2
    i = if (wide) {
        var j = i
        while (j + 1 < start.size && !(start[j].toInt() == 0 && start[j + 1].toInt() == 0)) j += 2
        j + 2
    } else {
        val zero = start.indexOf(0, i)
        if (zero < 0) return null
        zero + 1
    }
    if (i >= size) return null
    return EmbeddedPicture(body + i, size - i, mime.ifBlank { null })
}

/** An USLT frame: encoding, language, a description ended by a zero, then the text. */
internal fun id3Lyrics(bytes: ByteArray): String? {
    if (bytes.size < 5) return null
    val encoding = bytes[0].toInt()
    val wide = encoding == 1 || encoding == 2
    var i = 4
    if (wide) {
        while (i + 1 < bytes.size && !(bytes[i].toInt() == 0 && bytes[i + 1].toInt() == 0)) i += 2
        i += 2
    } else {
        while (i < bytes.size && bytes[i].toInt() != 0) i++
        i += 1
    }
    if (i >= bytes.size) return null
    val text = bytes.copyOfRange(i, bytes.size)
    return when (encoding) {
        1 -> utf16(text, bigEndian = null)
        2 -> utf16(text, bigEndian = true)
        3 -> text.decodeToString()
        else -> latin1(text)
    }.trimEnd('\u0000')
}

internal fun id3Text(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    val data = bytes.copyOfRange(1, bytes.size)
    return when (bytes[0].toInt()) {
        1 -> utf16(data, bigEndian = null)
        2 -> utf16(data, bigEndian = true)
        3 -> data.decodeToString()
        else -> latin1(data)
    }.trimEnd('\u0000')
}

internal suspend fun mpegDuration(file: Chunks, from: Long, size: Long): Long? {
    val window = file.bytes(from, SYNC_WINDOW)
    var i = 0
    while (i + 4 <= window.size) {
        if (window[i].toInt() and 0xFF == 0xFF && window[i + 1].toInt() and 0xE0 == 0xE0) {
            val frame = MpegFrame.parse(window, i)
            val next = frame?.let { i + it.length }
            if (frame != null && next != null && next + 4 <= window.size && MpegFrame.parse(window, next) != null) {
                val frames = vbrFrames(file, from + i, frame)
                if (frames != null && frames > 0) return frames * frame.samplesPerFrame * 1000L / frame.sampleRate
                val audioBytes = size - from - i
                return audioBytes * 8L / frame.bitrateKbps
            }
        }
        i++
    }
    return null
}

internal suspend fun vbrFrames(file: Chunks, frameStart: Long, frame: MpegFrame): Long? {
    val header = file.bytes(frameStart, 160)
    val xing = 4 + if (frame.mpeg1) (if (frame.mono) 17 else 32) else (if (frame.mono) 9 else 17)
    val tag = header.ascii(xing, 4)
    if (tag == "Xing" || tag == "Info") {
        val flags = be32(header, xing + 4)
        if (flags and 1L != 0L) return be32(header, xing + 8)
    }
    if (header.ascii(36, 4) == "VBRI") return be32(header, 36 + 14)
    return null
}

internal class MpegFrame(val mpeg1: Boolean, val mono: Boolean, val sampleRate: Int, val bitrateKbps: Int, val samplesPerFrame: Int, val length: Int) {
    companion object {
        private val RATES = listOf(intArrayOf(44100, 48000, 32000), intArrayOf(22050, 24000, 16000), intArrayOf(11025, 12000, 8000))
        private val V1 = listOf(
            intArrayOf(32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448),
            intArrayOf(32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384),
            intArrayOf(32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320),
        )
        private val V2L1 = intArrayOf(32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176, 192, 224, 256)
        private val V2L23 = intArrayOf(8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)

        fun parse(b: ByteArray, i: Int): MpegFrame? {
            val b1 = b[i + 1].toInt() and 0xFF
            val b2 = b[i + 2].toInt() and 0xFF
            val b3 = b[i + 3].toInt() and 0xFF
            val versionBits = (b1 shr 3) and 3
            val layerBits = (b1 shr 1) and 3
            val bitrateIndex = b2 shr 4
            val rateIndex = (b2 shr 2) and 3
            if (versionBits == 1 || layerBits == 0 || bitrateIndex == 0 || bitrateIndex == 15 || rateIndex == 3) return null
            val mpeg1 = versionBits == 3
            val layer = 4 - layerBits
            val rate = RATES[if (mpeg1) 0 else if (versionBits == 2) 1 else 2][rateIndex]
            val bitrate = if (mpeg1) V1[layer - 1][bitrateIndex - 1] else if (layer == 1) V2L1[bitrateIndex - 1] else V2L23[bitrateIndex - 1]
            val spf = when (layer) {
                1 -> 384
                2 -> 1152
                else -> if (mpeg1) 1152 else 576
            }
            val padding = (b2 shr 1) and 1
            val length = if (layer == 1) (12 * bitrate * 1000 / rate + padding) * 4 else spf / 8 * bitrate * 1000 / rate + padding
            return MpegFrame(mpeg1, (b3 shr 6) == 3, rate, bitrate, spf, length)
        }
    }
}
