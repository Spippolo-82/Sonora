package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_column_duration
import io.ymusic.ui.resources.library_sort_source
import io.ymusic.ui.resources.tag_album
import io.ymusic.ui.resources.tag_artist
import io.ymusic.ui.resources.tag_title
import org.jetbrains.compose.resources.stringResource

/**
 * The cells a Library list shows in a wide window: a song's artist, album and [duration]; anything else's subtitle,
 * then its source's name while the list mixes [sources].
 */
internal class LibraryColumns(val title: String, val names: List<String>, val duration: String?, val sources: Boolean, private val labels: Map<String, String>) {
    fun cells(hit: SearchHit): List<String?> = when {
        duration != null -> if (hit.artist == null && hit.album == null) listOf(hit.subtitle, null) else listOf(hit.artist, hit.album)
        sources -> listOf(hit.subtitle, labels[hit.source])
        else -> listOf(hit.subtitle)
    }
}

@Composable
internal fun rememberLibraryColumns(kind: SearchKind, hits: List<SearchHit>, labels: Map<String, String>): LibraryColumns {
    val title = stringResource(Res.string.tag_title)
    val artist = stringResource(Res.string.tag_artist)
    val album = stringResource(Res.string.tag_album)
    val duration = stringResource(Res.string.library_column_duration)
    val source = stringResource(Res.string.library_sort_source)
    return remember(kind, hits, labels, title, artist, album, duration, source) {
        if (kind == SearchKind.Songs) {
            LibraryColumns(title, listOf(artist, album), duration, sources = false, labels)
        } else {
            val mixed = hits.distinctBy { it.source }.size > 1
            val second = if (kind == SearchKind.Albums) artist else ""
            LibraryColumns(title, if (mixed) listOf(second, source) else listOf(second), null, mixed, labels)
        }
    }
}
