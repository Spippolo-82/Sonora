package io.sonora.core.model

/** A sung word from [startMs]; [text] keeps its trailing space. */
data class LyricWord(val startMs: Long, val text: String)

/**
 * One lyrics line; [timeMs] is null in unsynced lyrics. [words] are set for word-synced (enhanced LRC) lines;
 * [endMs] is when the line's last word ends, when the source says.
 */
data class LyricLine(val timeMs: Long?, val text: String, val words: List<LyricWord>? = null, val endMs: Long? = null)

/** [source] names where the lyrics came from: the music server's kind, or LRCLIB. */
data class Lyrics(val lines: List<LyricLine>, val source: String) {
    val synced: Boolean get() = lines.isNotEmpty() && lines.all { it.timeMs != null }

    val wordSynced: Boolean get() = synced && lines.any { it.words != null }

    /** The same lyrics [offsetMs] later (earlier when negative). */
    fun shifted(offsetMs: Long): Lyrics = if (offsetMs == 0L || !synced) {
        this
    } else {
        copy(
            lines = lines.map { line ->
                line.copy(
                    timeMs = line.timeMs?.let { (it + offsetMs).coerceAtLeast(0) },
                    endMs = line.endMs?.let { (it + offsetMs).coerceAtLeast(0) },
                    words = line.words?.map { it.copy(startMs = (it.startMs + offsetMs).coerceAtLeast(0)) },
                )
            },
        )
    }

    /** When line [index] stops being sung: its own end, else the next line's start. */
    fun endOf(index: Int): Long? = lines[index].endMs ?: lines.getOrNull(index + 1)?.timeMs

    /** Index of the line sung at [positionMs], or -1 before the first one. */
    fun lineAt(positionMs: Long): Int {
        if (!synced) return -1
        var low = 0
        var high = lines.lastIndex
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs!! <= positionMs) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }
}
