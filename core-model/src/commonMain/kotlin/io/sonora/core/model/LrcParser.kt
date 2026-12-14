package io.sonora.core.model

/** LRC lyrics, enhanced (word-timed) LRC included. */
object LrcParser {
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
}
