package io.sonora.source.server

import io.sonora.core.model.LyricLine
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import projectcommon.json.boolOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull

internal object StructuredLyrics {
    /**
     * OpenSubsonic `structuredLyrics` (and Navidrome's native `lyrics` field, the same list as a JSON string):
     * `[{lang, synced, offset?, line: [{start?, value}]}]`. The synced entry wins over a plain one.
     */
    fun parse(entries: List<JsonObject>): List<LyricLine>? {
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

    fun parse(array: JsonArray): List<LyricLine>? = parse(array.filterIsInstance<JsonObject>())
}
