package io.sonora.ui.server

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.ui.library.entityMenu
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CardTextBottom
import io.ymusic.ui.CardTextInset
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemPress
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.artist_about
import io.ymusic.ui.resources.artist_less
import io.ymusic.ui.resources.artist_more
import io.ymusic.ui.resources.artist_wikipedia
import io.ymusic.ui.server.rememberAlbumMark
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SectionHeading(label: StringResource) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** The biography, a few lines until tapped when it has more; Wikipedia's says so and links its page. */
@Composable
internal fun Biography(text: String, fromWikipedia: Boolean, pageUrl: String?) {
    var expanded by remember(text) { mutableStateOf(false) }
    var cut by remember(text) { mutableStateOf(false) }
    val canExpand = cut || expanded
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(enabled = canExpand) { expanded = !expanded }
            .padding(16.dp),
    ) {
        Text(stringResource(Res.string.artist_about), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) cut = it.hasVisualOverflow },
            modifier = Modifier.padding(top = 6.dp),
        )
        val wikipedia = pageUrl?.takeIf { fromWikipedia }
        if (canExpand || wikipedia != null) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (canExpand) {
                        Text(
                            stringResource(if (expanded) Res.string.artist_less else Res.string.artist_more),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (wikipedia != null) TextButton(onClick = { uriHandler.openUri(wikipedia) }) { Text(stringResource(Res.string.artist_wikipedia)) }
            }
        }
    }
}

@Composable
internal fun GridAlbum(server: MusicServer, album: ServerAlbum, showArtist: Boolean = false, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).itemPress(onClick, entityMenu(album.canonical(server.account).withArtwork(cover))).padding(bottom = CardTextBottom)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))) {
            ArtImage(cover, RoundedCornerShape(12.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 40.dp) }
            CoverBadgeMarks(rememberAlbumMark(server, album))
        }
        Column(Modifier.padding(horizontal = CardTextInset)) {
            Text(album.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            val line = if (showArtist) listOfNotNull(album.artist, album.year?.toString()).joinToString(" · ") else album.year?.toString()
            line?.takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

internal val ARTIST_PICTURE = 180.dp
