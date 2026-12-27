package io.sonora.feature.playlists.files

import io.sonora.core.spi.playlists.ImportedPlaylist
import io.sonora.core.spi.playlists.UnknownPlaylistFileException
import io.sonora.core.spi.playlists.WantedSong

/** The XML property list Apple Music exports: `Tracks` by id, then `Playlists` naming their songs by those ids. */
internal fun parseApplePlist(text: String): List<ImportedPlaylist> {
    val root = PlistParser(text).parse() as? Map<*, *> ?: throw UnknownPlaylistFileException("the property list is not a library")
    val tracks = root["Tracks"] as? Map<*, *> ?: throw UnknownPlaylistFileException("the property list has no tracks")
    val songs = tracks.entries.mapNotNull { (id, value) ->
        val track = value as? Map<*, *> ?: return@mapNotNull null
        val title = track["Name"] as? String ?: return@mapNotNull null
        id to WantedSong(title, (track["Artist"] as? String).orEmpty(), track["Album"] as? String, (track["Total Time"] as? String)?.toLongOrNull())
    }.toMap()
    return (root["Playlists"] as? List<*>).orEmpty().mapNotNull { value ->
        val list = value as? Map<*, *> ?: return@mapNotNull null
        // The library itself is exported as a playlist, beside the user's own.
        if (list["Master"] == "true" || "Distinguished Kind" in list) return@mapNotNull null
        val members = (list["Playlist Items"] as? List<*>).orEmpty().mapNotNull { songs[(it as? Map<*, *>)?.get("Track ID")] }
        ImportedPlaylist(list["Name"] as? String, members)
    }
}

/** The part of the property list format a library uses: `dict` as a map, `array` as a list, any other value as its text. */
private class PlistParser(private val text: String) {
    private var at = 0

    fun parse(): Any? {
        at = text.indexOf("<plist")
        if (at < 0) throw UnknownPlaylistFileException("not a property list")
        tag()
        return value(tag())
    }

    private fun value(tag: String): Any? = when (tag) {
        "dict" -> buildMap {
            while (true) {
                val next = tag()
                if (next == "/dict") break
                if (next != "key") throw UnknownPlaylistFileException("a dict without a key")
                val key = content("key")
                put(key, value(tag()))
            }
        }
        "array" -> buildList {
            while (true) {
                val next = tag()
                if (next == "/array") break
                add(value(next))
            }
        }
        "dict/", "true/", "false/", "array/", "string/" -> when (tag) {
            "dict/" -> emptyMap<String, Any?>()
            "array/" -> emptyList<Any?>()
            "string/" -> ""
            else -> tag.dropLast(1)
        }
        else -> content(tag)
    }

    /** The next tag's name, with its slash; attributes and comments are skipped. */
    private fun tag(): String {
        while (true) {
            val open = text.indexOf('<', at)
            val comment = open >= 0 && text.startsWith("<!--", open)
            val close = if (open < 0) -1 else if (comment) text.indexOf("-->", open) else text.indexOf('>', open)
            if (close < 0) throw UnknownPlaylistFileException("the property list is cut short")
            at = close + if (comment) 3 else 1
            if (comment) continue
            val inside = text.substring(open + 1, close).trim()
            return if (inside.endsWith('/')) inside.dropLast(1).trim() + "/" else inside.substringBefore(' ')
        }
    }

    private fun content(tag: String): String {
        val close = text.indexOf("</$tag>", at)
        if (close < 0) throw UnknownPlaylistFileException("the property list is cut short")
        return unescape(text.substring(at, close)).also { at = close + tag.length + 3 }
    }

    private fun unescape(value: String): String = if ('&' !in value) {
        value
    } else {
        ENTITY.replace(value) { match ->
            val name = match.groupValues[1]
            when {
                name.startsWith("#x") -> name.drop(2).toIntOrNull(16)?.let(::codePoint)
                name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePoint)
                else -> NAMED[name]
            } ?: match.value
        }
    }

    private fun codePoint(code: Int): String = if (code < 0x10000) {
        code.toChar().toString()
    } else {
        val offset = code - 0x10000
        charArrayOf((0xD800 + (offset shr 10)).toChar(), (0xDC00 + (offset and 0x3FF)).toChar()).concatToString()
    }

    private companion object {
        val ENTITY = Regex("""&(#?\w+);""")
        val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'")
    }
}
