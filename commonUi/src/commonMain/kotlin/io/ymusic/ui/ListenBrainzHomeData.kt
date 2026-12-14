package io.ymusic.ui

import io.sonora.core.spi.LbArtist
import io.sonora.core.spi.LbArtistPick
import io.sonora.core.spi.LbPlaylist

/** The newest playlist of each generator, newest first: older weeks are already replaced. */
internal fun newestPerKind(playlists: List<LbPlaylist>): List<LbPlaylist> =
    playlists.groupBy { it.kind.ifBlank { it.shortTitle } }
        .values.map { group -> group.maxBy { it.createdMs ?: 0L } }
        .sortedByDescending { it.createdMs ?: 0L }

internal const val LB_ARTISTS_REFRESH_MS = 14L * 24 * 60 * 60 * 1000

/** Saved suggestions: a "savedAtMs\tuser" line, then one "mbid\tname\tbecause\tscore" line per artist. */
internal class SavedLbArtists(val savedAtMs: Long, val user: String, val picks: List<LbArtistPick>)

private fun String.oneField() = replace('\t', ' ').replace('\n', ' ')

internal fun encodeLbArtists(saved: SavedLbArtists): String = buildString {
    append(saved.savedAtMs).append('\t').append(saved.user.oneField())
    saved.picks.forEach { pick ->
        append('\n').append(pick.artist.mbid.oneField()).append('\t').append(pick.artist.name.oneField())
            .append('\t').append(pick.because.oneField()).append('\t').append(pick.score)
    }
}

internal fun decodeLbArtists(text: String): SavedLbArtists? {
    val lines = text.lines()
    val head = lines.first().split('\t')
    val savedAt = head.getOrNull(0)?.toLongOrNull() ?: return null
    val user = head.getOrNull(1) ?: return null
    val picks = lines.drop(1).mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size != 4) return@mapNotNull null
        val score = parts[3].toIntOrNull() ?: return@mapNotNull null
        LbArtistPick(LbArtist(parts[0], parts[1]), parts[2], score)
    }
    return SavedLbArtists(savedAt, user, picks)
}
