package io.ymusic.ui.lyrics

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import projectcommon.json.boolOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull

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

internal object LyricsParser {
    private val STAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val TAG = Regex("""^\[[a-zA-Z]+:.*]$""")
    private val WORD_STAMP = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
    private val WORD_STAMP_GROUPS = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")

    /** LRC, or plain text when no line carries a time stamp. Metadata tags (`[ar:…]`) are dropped. */
    fun parse(text: String): List<LyricLine> {
        val rows = text.replace("\r\n", "\n").replace('\r', '\n').lines()
        val timed = mutableListOf<LyricLine>()
        var sawStamp = false
        for (row in rows) {
            val trimmed = row.trim()
            if (TAG.matches(trimmed)) continue
            var rest = trimmed
            val stamps = mutableListOf<Long>()
            while (true) {
                val match = STAMP.matchAt(rest, 0) ?: break
                stamps += millis(match)
                rest = rest.substring(match.range.last + 1)
            }
            if (stamps.isEmpty()) continue
            sawStamp = true
            val line = rest.replace(WORD_STAMP, "").replace(Regex("\\s+"), " ").trim()
            val (words, end) = words(rest, stamps.first())
            stamps.forEach { start -> timed += LyricLine(start, line, words?.shift(start - stamps.first()), end?.plus(start - stamps.first())) }
        }
        if (sawStamp) return timed.sortedBy { it.timeMs }.dropWhile { it.text.isEmpty() }
        return rows.map { it.trimEnd() }.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
            .map { LyricLine(null, it) }
    }

    /**
     * Enhanced LRC word stamps (`<00:12.30>word <00:12.80>next`). A stamp with no word after it marks where the
     * line ends. Null when the line has no word stamps.
     */
    private fun words(rest: String, lineStart: Long): Pair<List<LyricWord>?, Long?> {
        val stamps = WORD_STAMP_GROUPS.findAll(rest).toList()
        if (stamps.isEmpty()) return null to null
        val words = mutableListOf<LyricWord>()
        val lead = rest.substring(0, stamps.first().range.first)
        if (lead.isNotBlank()) words += LyricWord(lineStart, lead.trimStart())
        var end: Long? = null
        stamps.forEachIndexed { i, match ->
            val textEnd = stamps.getOrNull(i + 1)?.range?.first ?: rest.length
            val text = rest.substring(match.range.last + 1, textEnd)
            val at = millis(match)
            if (text.isBlank()) {
                if (i == stamps.lastIndex) end = at else words.lastOrNull()?.let { words[words.lastIndex] = it.copy(text = it.text + text) }
            } else {
                words += LyricWord(at, text)
            }
        }
        if (words.isEmpty()) return null to end
        words[words.lastIndex] = words.last().let { it.copy(text = it.text.trimEnd()) }
        return words to end
    }

    private fun List<LyricWord>.shift(by: Long) = if (by == 0L) this else map { it.copy(startMs = it.startMs + by) }

    private fun millis(match: MatchResult): Long {
        val (minutes, seconds, fraction) = match.destructured
        val fractionMs = when (fraction.length) {
            0 -> 0L
            1 -> fraction.toLong() * 100
            2 -> fraction.toLong() * 10
            else -> fraction.take(3).toLong()
        }
        return minutes.toLong() * 60_000 + seconds.toLong() * 1_000 + fractionMs
    }

    /**
     * OpenSubsonic `structuredLyrics` (and Navidrome's native `lyrics` field, the same list as a JSON string):
     * `[{lang, synced, offset?, line: [{start?, value}]}]`. The synced entry wins over a plain one.
     */
    fun structured(entries: List<JsonObject>): List<LyricLine>? {
        val entry = entries.firstOrNull { it.boolOrNull("synced") == true && it.objects("line").isNotEmpty() }
            ?: entries.firstOrNull { it.objects("line").isNotEmpty() }
            ?: return null
        val synced = entry.boolOrNull("synced") == true
        val offset = entry.longOrNull("offset") ?: 0L
        return entry.objects("line").map { line ->
            val start = line.longOrNull("start")
            LyricLine(
                timeMs = if (synced && start != null) (start + offset).coerceAtLeast(0) else null,
                text = line.stringOrNull("value").orEmpty().trim(),
            )
        }.let { lines -> if (synced && lines.any { it.timeMs == null }) lines.map { it.copy(timeMs = null) } else lines }
    }

    fun structured(array: JsonArray): List<LyricLine>? = structured(array.filterIsInstance<JsonObject>())
}
