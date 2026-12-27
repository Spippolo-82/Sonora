package io.sonora.feature.playlists.files

import io.sonora.core.spi.playlists.ImportedPlaylist
import io.sonora.core.spi.playlists.WantedSong

/** An M3U list by its `#EXTINF` lines ("seconds,Artist - Title"), or by the file names where it has none. */
internal fun parseM3u(text: String, name: String?): ImportedPlaylist {
    var listName = name
    var info: WantedSong? = null
    val songs = mutableListOf<WantedSong>()
    text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
        when {
            line.startsWith("#EXTINF:") -> {
                val length = line.removePrefix("#EXTINF:").substringBefore(',').trim().substringBefore(' ')
                info = named(line.substringAfter(',', ""), length.toDoubleOrNull()?.takeIf { it > 0 }?.let { (it * 1000).toLong() })
            }
            line.startsWith("#PLAYLIST:") -> listName = line.removePrefix("#PLAYLIST:").trim().ifEmpty { name }
            line.startsWith("#") -> Unit
            else -> {
                (info ?: named(fileTitle(line), durationMs = null))?.let(songs::add)
                info = null
            }
        }
    }
    return ImportedPlaylist(listName, songs)
}

private fun named(text: String, durationMs: Long?): WantedSong? {
    val artist = text.substringBefore(" - ", "").trim()
    val title = (if (artist.isEmpty()) text else text.substringAfter(" - ")).trim()
    return if (title.isEmpty()) null else WantedSong(title, artist, durationMs = durationMs)
}

/** "/music/01 - Song.mp3" → "Song": the track number in front is not part of the title. */
private fun fileTitle(path: String): String = path.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').replace(TRACK_NUMBER, "")

private val TRACK_NUMBER = Regex("""^\d{1,3}(\s*[-.]\s*|\s+)""")
