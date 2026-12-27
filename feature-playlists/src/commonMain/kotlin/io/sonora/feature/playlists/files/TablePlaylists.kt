package io.sonora.feature.playlists.files

import io.sonora.core.spi.playlists.ImportedPlaylist
import io.sonora.core.spi.playlists.UnknownPlaylistFileException
import io.sonora.core.spi.playlists.WantedSong

/**
 * A table with a header row: the CSV of the export tools, or the tab-separated text Apple Music writes. A column
 * naming the playlist splits the rows into as many playlists.
 */
internal fun parseTable(text: String, name: String?): List<ImportedPlaylist> {
    val header = text.lineSequence().first()
    val separator = listOf('\t', ';', ',').maxBy { mark -> header.count { it == mark } }
    val rows = parseRows(text, separator)
    val titles = rows.first().map { it.trim().lowercase() }
    fun column(names: List<String>): Int? = names.firstNotNullOfOrNull { wanted -> titles.indexOf(wanted).takeIf { it >= 0 } }
    // Apple Music translates its headers, but keeps the first columns' order.
    val apple = separator == '\t' && titles.size >= APPLE_MIN_COLUMNS
    val title = column(TITLE) ?: 0.takeIf { apple }
    val artist = column(ARTIST) ?: 1.takeIf { apple }
    if (title == null || artist == null) throw UnknownPlaylistFileException("the table has no title and artist columns")
    val album = column(ALBUM)
    val playlist = column(PLAYLIST)
    val millis = column(DURATION_MS)
    val time = column(DURATION)
    val songs = rows.drop(1).mapNotNull { row ->
        fun cell(index: Int?): String? = index?.let(row::getOrNull)?.trim()?.takeIf { it.isNotEmpty() }
        val song = WantedSong(
            title = cell(title) ?: return@mapNotNull null,
            artist = cell(artist).orEmpty(),
            album = cell(album),
            durationMs = cell(millis)?.toDoubleOrNull()?.toLong() ?: cell(time)?.let(::parseDuration),
        )
        (cell(playlist) ?: name) to song
    }
    return songs.groupBy({ it.first }, { it.second }).map { (list, members) -> ImportedPlaylist(list, members) }
}

/** `m:ss`, `h:mm:ss` or plain seconds, in milliseconds. */
internal fun parseDuration(text: String): Long? {
    val parts = text.split(':').map { it.trim().toLongOrNull() ?: return null }
    return parts.fold(0L) { total, part -> total * 60 + part }.takeIf { it > 0 }?.times(1000)
}

/** RFC 4180 rows: a quoted cell may hold the separator, a line break and doubled quotes. Blank lines are left out. */
private fun parseRows(text: String, separator: Char): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var index = 0
    fun endRow() {
        row += cell.toString()
        cell.clear()
        if (row.any { it.isNotBlank() }) rows += row
        row = mutableListOf()
    }
    while (index < text.length) {
        val char = text[index]
        when {
            quoted && char == '"' && text.getOrNull(index + 1) == '"' -> {
                cell.append('"')
                index++
            }
            quoted && char == '"' -> quoted = false
            quoted -> cell.append(char)
            char == '"' && cell.isEmpty() && separator != '\t' -> quoted = true
            char == separator -> {
                row += cell.toString()
                cell.clear()
            }
            char == '\n' || char == '\r' -> endRow()
            else -> cell.append(char)
        }
        index++
    }
    endRow()
    return rows
}

private const val APPLE_MIN_COLUMNS = 10

private val TITLE = listOf("track name", "title", "track title", "song", "song name", "name", "track", "titolo", "nome", "brano")
private val ARTIST = listOf("artist name(s)", "artist name", "artist", "artists", "artist(s)", "artista", "artisti")
private val ALBUM = listOf("album name", "album", "album title")
private val PLAYLIST = listOf("playlist name", "playlist", "playlist title")
private val DURATION_MS = listOf("duration (ms)", "track duration (ms)", "duration_ms", "durationms")
private val DURATION = listOf("duration", "time", "length", "durata")
