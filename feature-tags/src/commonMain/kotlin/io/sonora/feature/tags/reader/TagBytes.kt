package io.sonora.feature.tags.reader

import io.sonora.core.spi.tags.RangeRead

internal fun ByteArray.startsWith(text: String): Boolean = size >= text.length && ascii(0, text.length) == text

internal fun ByteArray.ascii(at: Int, length: Int): String {
    if (at < 0 || length <= 0 || at + length > size) return ""
    return CharArray(length) { (this[at + it].toInt() and 0xFF).toChar() }.concatToString()
}

internal fun ByteArray.indexOf(value: Byte, from: Int): Int {
    for (i in from until size) if (this[i] == value) return i
    return -1
}

internal fun latin1(b: ByteArray): String = CharArray(b.size) { (b[it].toInt() and 0xFF).toChar() }.concatToString()

internal fun utf16(b: ByteArray, bigEndian: Boolean?): String {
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

internal fun syncsafe(b: ByteArray, at: Int): Long =
    ((b[at].toLong() and 0x7F) shl 21) or ((b[at + 1].toLong() and 0x7F) shl 14) or ((b[at + 2].toLong() and 0x7F) shl 7) or (b[at + 3].toLong() and 0x7F)

internal fun be16(b: ByteArray, at: Int): Int = ((b[at].toInt() and 0xFF) shl 8) or (b[at + 1].toInt() and 0xFF)

internal fun be24(b: ByteArray, at: Int): Int = ((b[at].toInt() and 0xFF) shl 16) or ((b[at + 1].toInt() and 0xFF) shl 8) or (b[at + 2].toInt() and 0xFF)

internal fun be32(b: ByteArray, at: Int): Long {
    if (at < 0 || at + 4 > b.size) return 0
    return ((b[at].toLong() and 0xFF) shl 24) or ((b[at + 1].toLong() and 0xFF) shl 16) or ((b[at + 2].toLong() and 0xFF) shl 8) or (b[at + 3].toLong() and 0xFF)
}

internal fun be64(b: ByteArray, at: Int): Long = (be32(b, at) shl 32) or be32(b, at + 4)

internal fun le16(b: ByteArray, at: Int): Int = if (at + 2 > b.size) 0 else (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)

internal fun le32(b: ByteArray, at: Int): Long {
    if (at < 0 || at + 4 > b.size) return 0
    return (b[at].toLong() and 0xFF) or ((b[at + 1].toLong() and 0xFF) shl 8) or ((b[at + 2].toLong() and 0xFF) shl 16) or ((b[at + 3].toLong() and 0xFF) shl 24)
}

internal fun le64(b: ByteArray, at: Int): Long = le32(b, at) or (le32(b, at + 4) shl 32)

/** Reads through [CHUNK]-sized pieces kept in memory, so walking a tag's headers costs one request per piece. */
internal class Chunks(private val read: RangeRead, private val size: Long) {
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

internal const val CHUNK = 64 * 1024
internal const val CHUNKS_KEPT = 16
internal const val TEXT_MAX = 64 * 1024
internal const val COMMENT_MAX = 1024 * 1024
internal const val PICTURE_HEADER_MAX = 4096
internal const val SYNC_WINDOW = 64 * 1024
internal const val FLAC_BLOCKS_MAX = 64
internal const val OGG_HEAD = 256 * 1024
internal const val OGG_TAIL = 64 * 1024
