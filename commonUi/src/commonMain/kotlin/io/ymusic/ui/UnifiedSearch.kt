package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.Episode
import io.sonora.core.spi.Podcast
import io.sonora.ui.library.HitMenu
import io.sonora.ui.library.LibraryTrack
import io.sonora.ui.search.SearchFanOut
import io.ymusic.settings.AppSettings
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_tab_albums
import io.ymusic.ui.resources.library_tab_artists
import io.ymusic.ui.resources.library_tab_songs
import io.ymusic.ui.resources.nd_tab_playlists
import io.ymusic.ui.resources.search_kind_podcasts
import io.ymusic.ui.resources.search_kind_videos
import org.jetbrains.compose.resources.StringResource

/** The kinds Search groups its results by, in the order it shows them. */
internal enum class SearchKind(val label: StringResource, val icon: ImageVector) {
    Songs(Res.string.library_tab_songs, Symbols.Outlined.MusicNote),
    Albums(Res.string.library_tab_albums, Symbols.Outlined.Album),
    Artists(Res.string.library_tab_artists, Symbols.Outlined.Person),
    Playlists(Res.string.nd_tab_playlists, Symbols.AutoMirrored.Outlined.QueueMusic),
    Podcasts(Res.string.search_kind_podcasts, Symbols.Outlined.Podcasts),
    Videos(Res.string.search_kind_videos, Symbols.Outlined.OndemandVideo),
}

/** One result: what it is, which source has it, and what a tap does. */
@Immutable
internal class SearchHit(
    val key: String,
    val kind: SearchKind,
    val source: String,
    val title: String,
    val subtitle: String?,
    val art: String?,
    val round: Boolean = false,
    val entity: CanonicalEntity? = null,
    /** A library song, as the Library plays and lists it. */
    val track: LibraryTrack? = null,
    /** Stands in for the art when it has none; the [kind]'s own when null. */
    val icon: ImageVector? = null,
    /** What its menu in the Library acts on; a song's menu comes from [track] and [entity]. */
    val menu: HitMenu? = null,
    /** A song's own cells, for a list in columns. */
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long? = null,
    /** What the Library sorts by besides the names; null where the source does not say. */
    val addedAt: Long? = null,
    val year: Int? = null,
    val plays: Int? = null,
    /** What its heart and stars are kept under, and the ones its source listed, null where it does not tell; a device song has its own. */
    val rated: MediaUri? = null,
    val liked: Boolean? = null,
    val stars: Int? = null,
    /** What the podcasts' menu acts on: the podcast, and its [episode] when the hit is one. */
    val podcast: Podcast? = null,
    val episode: Episode? = null,
    val open: () -> Unit,
)

/** A source Search asks, keyed like [AppSettings.activeSources]; [find] is null for one [SearchFanOut] asks. */
internal class SearchSource(val key: String, val icon: ImageVector, val label: String, val find: (suspend (String) -> List<SearchHit>)? = null)

/** What a source's search answered: null while it runs; [error] is why it failed, when known. */
internal class SourceAnswer(val hits: List<SearchHit>?, val failed: Boolean, val error: Throwable? = null)

@Composable
internal fun HitRow(hit: SearchHit, sourceIcon: ImageVector?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val shape = if (hit.round) CircleShape else RoundedCornerShape(10.dp)
        Box(Modifier.size(52.dp).clip(shape), contentAlignment = Alignment.Center) {
            ArtImage(hit.art, shape) { ThumbPlaceholder(hit.kind.icon, 24.dp) }
        }
        Column(Modifier.weight(1f)) {
            Text(hit.title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            hit.subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        sourceIcon?.let { Icon(it, null, Modifier.size(16.dp), tint = DesignColors.InkFaint) }
    }
}
