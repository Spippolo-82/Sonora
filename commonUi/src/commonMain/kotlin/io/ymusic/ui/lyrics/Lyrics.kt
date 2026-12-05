package io.ymusic.ui.lyrics

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import projectcommon.json.boolOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull

/** One lyrics line; [timeMs] is null in unsynced lyrics. */
data class LyricLine(val timeMs: Long?, val text: String)

enum class LyricsSource(val label: String) { Navidrome("Navidrome"), LrcLib("LRCLIB") }

data class Lyrics(val lines: List<LyricLine>, val source: LyricsSource) {
    val synced: Boolean get() = lines.isNotEmpty() && lines.all { it.timeMs != null }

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
            val line = rest.replace(WORD_STAMP, "").trim()
            stamps.forEach { timed += LyricLine(it, line) }
        }
        if (sawStamp) return timed.sortedBy { it.timeMs }.dropWhile { it.text.isEmpty() }
        return rows.map { it.trimEnd() }.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
            .map { LyricLine(null, it) }
    }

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
