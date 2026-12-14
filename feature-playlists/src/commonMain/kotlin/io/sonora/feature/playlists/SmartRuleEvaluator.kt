package io.sonora.feature.playlists

import io.sonora.core.spi.playlists.SmartField
import io.sonora.core.spi.playlists.SmartFieldKind
import io.sonora.core.spi.playlists.SmartOp
import io.sonora.core.spi.playlists.SmartPlayStat
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.core.spi.playlists.SmartRule
import io.sonora.core.spi.playlists.SmartSong
import io.sonora.core.spi.playlists.SmartSongStats
import io.sonora.core.spi.playlists.SmartSort

private const val DAY_MS = 86_400_000L

/** The [candidates] matching [playlist]'s rules, in its sort order and cut to its limit. */
internal fun <T : SmartSong> pickSmart(playlist: SmartPlaylist, candidates: List<T>, stats: SmartSongStats, now: Long): List<T> {
    val played = HashMap<SmartSong, SmartPlayStat?>()
    fun statOf(song: SmartSong) = played.getOrPut(song) { stats.playOf(song) }
    val rules = playlist.rules
    val matching = candidates.filter { song ->
        val stat = statOf(song)
        if (playlist.matchAll) rules.all { it.matches(song, stat, stats, now) } else rules.any { it.matches(song, stat, stats, now) }
    }
    val sorted = when (playlist.sort) {
        SmartSort.Random -> matching.shuffled()
        SmartSort.Title -> matching.sortedBy { it.title.lowercase() }
        SmartSort.Artist -> matching.sortedWith(compareBy({ it.artist?.lowercase() ?: "￿" }, { it.album?.lowercase() }, { it.trackNumber ?: Int.MAX_VALUE }))
        SmartSort.Album -> matching.sortedWith(compareBy({ it.album?.lowercase() ?: "￿" }, { it.trackNumber ?: Int.MAX_VALUE }))
        SmartSort.Year -> matching.sortedByDescending { it.year ?: Int.MIN_VALUE }
        SmartSort.Added -> matching.sortedByDescending { it.addedAt ?: Long.MIN_VALUE }
        SmartSort.MostPlayed -> matching.sortedByDescending { statOf(it)?.watchTimeMs ?: 0L }
        SmartSort.RecentlyPlayed -> matching.sortedByDescending { statOf(it)?.lastPlayedAt ?: 0L }
        SmartSort.Rating -> matching.sortedByDescending { stats.markOf(it).rating }
    }
    return if (playlist.limit > 0) sorted.take(playlist.limit) else sorted
}

private fun SmartRule.matches(item: SmartSong, stat: SmartPlayStat?, stats: SmartSongStats, now: Long): Boolean = when (field.kind) {
    SmartFieldKind.Text -> {
        val text = when (field) {
            SmartField.Title -> item.title
            SmartField.Artist -> item.artist
            SmartField.Album -> item.album
            else -> item.genre
        }.orEmpty().lowercase()
        val wanted = value.trim().lowercase()
        when (op) {
            SmartOp.NotContains -> !text.contains(wanted)
            SmartOp.Is -> text == wanted
            else -> text.contains(wanted)
        }
    }
    SmartFieldKind.Number, SmartFieldKind.Stars -> {
        val actual = if (field == SmartField.Rating) stats.markOf(item).rating else item.year
        val n = value.trim().toIntOrNull()
        actual != null && n != null && when (op) {
            SmartOp.AtLeast -> actual >= n
            SmartOp.AtMost -> actual <= n
            else -> actual == n
        }
    }
    SmartFieldKind.Seconds -> {
        val seconds = item.durationMs?.div(1000)
        val n = value.trim().toLongOrNull()
        seconds != null && n != null && if (op == SmartOp.AtMost) seconds <= n else seconds >= n
    }
    SmartFieldKind.Bool -> stats.markOf(item).liked == (op == SmartOp.Is)
    SmartFieldKind.Days -> {
        val days = value.trim().toLongOrNull()
        if (days == null) {
            false
        } else {
            val at = if (field == SmartField.Added) item.addedAt else stat?.lastPlayedAt
            val within = at != null && at >= now - days * DAY_MS
            if (op == SmartOp.NotInLast) !within else within
        }
    }
    SmartFieldKind.Minutes -> {
        val minutes = (stat?.watchTimeMs ?: 0L) / 60_000L
        val n = value.trim().toLongOrNull()
        n != null && if (op == SmartOp.AtMost) minutes <= n else minutes >= n
    }
}
