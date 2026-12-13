package io.ymusic.ui.files

/**
 * Reads tags, duration, ReplayGain and the embedded picture's place from MP3 (ID3v2), FLAC, Ogg Vorbis/Opus
 * and MP4/M4A files through ranged reads, so a file in a network folder is read in a few small requests.
 */
object TagReader {
    suspend fun read(name: String, size: Long, read: RangeRead): FileTags = read(name, size, read, withLyrics = false)

    /** The lyrics written in the file's tags (ID3 USLT, Vorbis LYRICS, MP4 ©lyr), or null. */
    suspend fun lyrics(name: String, size: Long, read: RangeRead): String? = read(name, size, read, withLyrics = true).lyrics

    private suspend fun read(name: String, size: Long, read: RangeRead, withLyrics: Boolean): FileTags {
        val file = Chunks(read, size)
        val head = file.bytes(0, 12)
        val tags = when {
            head.startsWith("fLaC") -> flac(file, 0)
            head.startsWith("ID3") -> {
                val end = id3End(head)
                if (file.bytes(end, 4).startsWith("fLaC")) flac(file, end) else mp3(file, size, withLyrics)
            }
            head.startsWith("OggS") -> ogg(file, size)
            head.size >= 8 && head.ascii(4, 4) == "ftyp" -> mp4(file, size)
            name.audioExtension() == "mp3" -> mp3(file, size, withLyrics)
            else -> FileTags()
        }
        return if (withLyrics) tags else tags.copy(lyrics = null)
    }

    // ---- MP3 ----

    private fun id3End(head: ByteArray): Long {
        val footer = if (head[5].toInt() and 0x10 != 0) 10 else 0
        return 10L + syncsafe(head, 6) + footer
    }

    private suspend fun mp3(file: Chunks, size: Long, withLyrics: Boolean): FileTags {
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

    private suspend fun id3Picture(file: Chunks, body: Long, size: Int, v22: Boolean): EmbeddedPicture? {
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
    private fun id3Lyrics(bytes: ByteArray): String? {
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

    private fun id3Text(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val data = bytes.copyOfRange(1, bytes.size)
        return when (bytes[0].toInt()) {
            1 -> utf16(data, bigEndian = null)
            2 -> utf16(data, bigEndian = true)
            3 -> data.decodeToString()
            else -> latin1(data)
        }.trimEnd('\u0000')
    }

    private suspend fun mpegDuration(file: Chunks, from: Long, size: Long): Long? {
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

    private suspend fun vbrFrames(file: Chunks, frameStart: Long, frame: MpegFrame): Long? {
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

    private class MpegFrame(val mpeg1: Boolean, val mono: Boolean, val sampleRate: Int, val bitrateKbps: Int, val samplesPerFrame: Int, val length: Int) {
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

    // ---- FLAC ----

    private suspend fun flac(file: Chunks, start: Long): FileTags {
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

    private suspend fun flacPicture(file: Chunks, body: Long): EmbeddedPicture? {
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

    private fun vorbisComments(b: ByteArray, at: Int, fields: MutableMap<String, String>) {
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

    // ---- Ogg ----

    private suspend fun ogg(file: Chunks, size: Long): FileTags {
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

    private fun oggPackets(b: ByteArray, want: Int): List<ByteArray> {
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

    // ---- MP4 ----

    private suspend fun mp4(file: Chunks, size: Long): FileTags {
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

    private suspend fun mp4Picture(file: Chunks, body: Long): EmbeddedPicture? {
        val h = file.bytes(body, 16)
        if (h.size < 16 || h.ascii(4, 4) != "data") return null
        val dataSize = be32(h, 0)
        val mime = when (be32(h, 8) and 0xFFFFFF) {
            14L -> "image/png"
            else -> "image/jpeg"
        }
        return EmbeddedPicture(body + 16, (dataSize - 16).toInt(), mime)
    }

    private suspend fun mp4Item(file: Chunks, type: String, body: Long, end: Long): Pair<String, String>? {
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

    // ---- shared ----

    private fun tagsOf(f: Map<String, String>, duration: Long?, picture: EmbeddedPicture?): FileTags = FileTags(
        title = f["TITLE"].clean(),
        artist = f["ARTIST"].clean(),
        album = f["ALBUM"].clean(),
        albumArtist = (f["ALBUMARTIST"] ?: f["ALBUM ARTIST"] ?: f["ALBUM_ARTIST"]).clean(),
        genre = f["GENRE"].clean(),
        track = f["TRACKNUMBER"]?.leadingInt(),
        disc = f["DISCNUMBER"]?.leadingInt(),
        year = (f["DATE"] ?: f["YEAR"] ?: f["ORIGINALDATE"])?.leadingInt()?.takeIf { it in 1000..9999 },
        durationMs = duration?.takeIf { it > 0 },
        gainDb = f["REPLAYGAIN_TRACK_GAIN"]?.decibels(),
        albumGainDb = f["REPLAYGAIN_ALBUM_GAIN"]?.decibels(),
        trackPeak = f["REPLAYGAIN_TRACK_PEAK"]?.trim()?.toDoubleOrNull(),
        albumPeak = f["REPLAYGAIN_ALBUM_PEAK"]?.trim()?.toDoubleOrNull(),
        picture = picture?.takeIf { it.length > 0 },
        lyrics = (f["LYRICS"] ?: f["UNSYNCEDLYRICS"] ?: f["UNSYNCED LYRICS"] ?: f["USLT"])?.removePrefix("\uFEFF").clean(),
    )

    private fun String?.clean(): String? = this?.trim()?.trimEnd('\u0000')?.takeIf { it.isNotEmpty() }

    private fun String.leadingInt(): Int? = trim().takeWhile { it in '0'..'9' }.toIntOrNull()

    private fun String.decibels(): Double? = trim().removeSuffix("dB").removeSuffix("db").trim().toDoubleOrNull()

    private fun genreName(value: String): String {
        val v = value.trim()
        val index = v.removePrefix("(").substringBefore(')').toIntOrNull()
        val rest = if (v.startsWith("(")) v.substringAfter(')').trim() else ""
        return when {
            rest.isNotEmpty() -> rest
            index != null -> GENRES.getOrNull(index) ?: v
            else -> v
        }
    }

    private fun ByteArray.startsWith(text: String): Boolean = size >= text.length && ascii(0, text.length) == text

    private fun ByteArray.ascii(at: Int, length: Int): String {
        if (at < 0 || length <= 0 || at + length > size) return ""
        return CharArray(length) { (this[at + it].toInt() and 0xFF).toChar() }.concatToString()
    }

    private fun ByteArray.indexOf(value: Byte, from: Int): Int {
        for (i in from until size) if (this[i] == value) return i
        return -1
    }

    private fun latin1(b: ByteArray): String = CharArray(b.size) { (b[it].toInt() and 0xFF).toChar() }.concatToString()

    private fun utf16(b: ByteArray, bigEndian: Boolean?): String {
        var i = 0
        var be = bigEndian ?: true
        val out = StringBuilder()
        while (i + 1 < b.size) {
            val unit = if (be) ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF) else ((b[i + 1].toInt() and 0xFF) shl 8) or (b[i].toInt() and 0xFF)
            i += 2
            when (unit) {
                0xFEFF -> if (bigEndian == null) continue
                0xFFFE -> if (bigEndian == null) {
                    be = !be
                    continue
                }
            }
            out.append(unit.toChar())
        }
        return out.toString()
    }

    private fun syncsafe(b: ByteArray, at: Int): Long =
        ((b[at].toLong() and 0x7F) shl 21) or ((b[at + 1].toLong() and 0x7F) shl 14) or ((b[at + 2].toLong() and 0x7F) shl 7) or (b[at + 3].toLong() and 0x7F)

    private fun be16(b: ByteArray, at: Int): Int = ((b[at].toInt() and 0xFF) shl 8) or (b[at + 1].toInt() and 0xFF)

    private fun be24(b: ByteArray, at: Int): Int = ((b[at].toInt() and 0xFF) shl 16) or ((b[at + 1].toInt() and 0xFF) shl 8) or (b[at + 2].toInt() and 0xFF)

    private fun be32(b: ByteArray, at: Int): Long {
        if (at < 0 || at + 4 > b.size) return 0
        return ((b[at].toLong() and 0xFF) shl 24) or ((b[at + 1].toLong() and 0xFF) shl 16) or ((b[at + 2].toLong() and 0xFF) shl 8) or (b[at + 3].toLong() and 0xFF)
    }

    private fun be64(b: ByteArray, at: Int): Long = (be32(b, at) shl 32) or be32(b, at + 4)

    private fun le16(b: ByteArray, at: Int): Int = if (at + 2 > b.size) 0 else (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, at: Int): Long {
        if (at < 0 || at + 4 > b.size) return 0
        return (b[at].toLong() and 0xFF) or ((b[at + 1].toLong() and 0xFF) shl 8) or ((b[at + 2].toLong() and 0xFF) shl 16) or ((b[at + 3].toLong() and 0xFF) shl 24)
    }

    private fun le64(b: ByteArray, at: Int): Long = le32(b, at) or (le32(b, at + 4) shl 32)

    /** Reads through [CHUNK]-sized pieces kept in memory, so walking a tag's headers costs one request per piece. */
    private class Chunks(private val read: RangeRead, private val size: Long) {
        private val chunks = LinkedHashMap<Long, ByteArray>()

        suspend fun bytes(offset: Long, length: Int): ByteArray {
            if (offset < 0 || length <= 0 || offset >= size) return ByteArray(0)
            val wanted = minOf(length.toLong(), size - offset).toInt()
            val out = ByteArray(wanted)
            var done = 0
            while (done < wanted) {
                val at = offset + done
                val index = at / CHUNK
                val chunk = chunk(index)
                val inChunk = (at - index * CHUNK).toInt()
                if (inChunk >= chunk.size) break
                val n = minOf(wanted - done, chunk.size - inChunk)
                chunk.copyInto(out, done, inChunk, inChunk + n)
                done += n
            }
            return if (done == wanted) out else out.copyOf(done)
        }

        private suspend fun chunk(index: Long): ByteArray = chunks[index] ?: run {
            val start = index * CHUNK
            read.read(start, minOf(CHUNK.toLong(), size - start).toInt()).also {
                chunks[index] = it
                if (chunks.size > CHUNKS_KEPT) chunks.remove(chunks.keys.first())
            }
        }
    }

    private const val CHUNK = 64 * 1024
    private const val CHUNKS_KEPT = 16
    private const val TEXT_MAX = 64 * 1024
    private const val COMMENT_MAX = 1024 * 1024
    private const val PICTURE_HEADER_MAX = 4096
    private const val SYNC_WINDOW = 64 * 1024
    private const val FLAC_BLOCKS_MAX = 64
    private const val OGG_HEAD = 256 * 1024
    private const val OGG_TAIL = 64 * 1024

    private val MULTI_KEYS = setOf("ARTIST", "GENRE")

    private val ID3_KEYS = mapOf(
        "TIT2" to "TITLE", "TT2" to "TITLE",
        "TPE1" to "ARTIST", "TP1" to "ARTIST",
        "TALB" to "ALBUM", "TAL" to "ALBUM",
        "TPE2" to "ALBUMARTIST", "TP2" to "ALBUMARTIST",
        "TCON" to "GENRE", "TCO" to "GENRE",
        "TRCK" to "TRACKNUMBER", "TRK" to "TRACKNUMBER",
        "TPOS" to "DISCNUMBER", "TPA" to "DISCNUMBER",
        "TDRC" to "DATE", "TYER" to "YEAR", "TYE" to "YEAR", "TDOR" to "ORIGINALDATE",
    )

    private val MP4_KEYS = mapOf(
        "©nam" to "TITLE",
        "©lyr" to "LYRICS",
        "©ART" to "ARTIST",
        "©alb" to "ALBUM",
        "aART" to "ALBUMARTIST",
        "©gen" to "GENRE",
        "gnre" to "GENRE",
        "trkn" to "TRACKNUMBER",
        "disk" to "DISCNUMBER",
        "©day" to "DATE",
    )

    private val GENRES = (
        "Blues|Classic Rock|Country|Dance|Disco|Funk|Grunge|Hip-Hop|Jazz|Metal|New Age|Oldies|Other|Pop|R&B|Rap|Reggae|Rock|" +
            "Techno|Industrial|Alternative|Ska|Death Metal|Pranks|Soundtrack|Euro-Techno|Ambient|Trip-Hop|Vocal|Jazz+Funk|Fusion|" +
            "Trance|Classical|Instrumental|Acid|House|Game|Sound Clip|Gospel|Noise|AlternRock|Bass|Soul|Punk|Space|Meditative|" +
            "Instrumental Pop|Instrumental Rock|Ethnic|Gothic|Darkwave|Techno-Industrial|Electronic|Pop-Folk|Eurodance|Dream|" +
            "Southern Rock|Comedy|Cult|Gangsta|Top 40|Christian Rap|Pop/Funk|Jungle|Native American|Cabaret|New Wave|Psychadelic|" +
            "Rave|Showtunes|Trailer|Lo-Fi|Tribal|Acid Punk|Acid Jazz|Polka|Retro|Musical|Rock & Roll|Hard Rock"
        ).split('|')
}
