package io.sonora.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.LocalImageLoader
import io.ymusic.ui.LocalSeekStyle
import io.ymusic.ui.PlayPausePill
import io.ymusic.ui.PlayerSeekRow
import io.ymusic.ui.PointerTooltip
import io.ymusic.ui.SeekStyle
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.YMusicTheme
import io.ymusic.ui.appPalette
import io.ymusic.ui.artistText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.resources.cd_next
import io.ymusic.ui.resources.cd_open_app
import io.ymusic.ui.resources.cd_previous
import io.ymusic.ui.resources.mini_player_nothing_playing
import io.ymusic.ui.resources.tray_next
import io.ymusic.ui.server.MarkButtons
import org.jetbrains.compose.resources.stringResource

/** The whole of the tray's popup, in the cover's colors: the song with its stars and heart, seek, transport and what comes next. */
@Composable
fun TrayPlayerCard(graph: AppGraph, onOpenApp: () -> Unit, onClose: () -> Unit) {
    val seekStyle by remember(graph) { graph.settings.flow(AppSettings.playerSeekStyle) }.collectAsStateWithLifecycle()
    YMusicTheme(appPalette(graph)) {
        CompositionLocalProvider(LocalImageLoader provides graph.imageLoader, LocalSeekStyle provides SeekStyle.of(seekStyle)) {
            CoverTheme(graph) { TrayCard(graph, onOpenApp, onClose) }
        }
    }
}

@Composable
private fun TrayCard(graph: AppGraph, onOpenApp: () -> Unit, onClose: () -> Unit) {
    val player = graph.player
    val queue by player.queue.collectAsStateWithLifecycle()
    val status by player.status.collectAsStateWithLifecycle()
    val item = queue.currentItem
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(coverBrush()).padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(80.dp).clip(TrayCoverShape)) {
                ArtImage(item?.displayThumbnailUrl, TrayCoverShape) { ThumbPlaceholder(Symbols.Default.MusicNote, 32.dp) }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    item?.displayTitle ?: stringResource(Res.string.mini_player_nothing_playing),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                artistText(item, status)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            MarkButtons(graph.playback, iconSize = 22.dp)
        }
        PlayerSeekRow(player, Modifier.padding(top = 10.dp))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundTonal(Symbols.AutoMirrored.Filled.OpenInNew, stringResource(Res.string.cd_open_app), onOpenApp)
            Spacer(Modifier.weight(1f))
            MediaLtr {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ActionIcon(Symbols.Default.SkipPrevious, stringResource(Res.string.cd_previous)) { player.skipPrev() }
                    PlayPausePill(player, Modifier.size(64.dp, 48.dp))
                    ActionIcon(Symbols.Default.SkipNext, stringResource(Res.string.cd_next)) { player.skipNext() }
                }
            }
            Spacer(Modifier.weight(1f))
            RoundTonal(Symbols.Default.Close, stringResource(Res.string.cd_close), onClose)
        }
        Spacer(Modifier.height(8.dp))
        queue.items.getOrNull(queue.currentIndex + 1)?.let { next ->
            Text(
                stringResource(Res.string.tray_next, listOfNotNull(next.displayTitle, next.displaySubtitle).joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RoundTonal(icon: ImageVector, label: String, onClick: () -> Unit) {
    PointerTooltip(label) {
        FilledTonalIconButton(onClick, Modifier.size(36.dp)) { Icon(icon, label, Modifier.size(18.dp)) }
    }
}

private val TrayCoverShape = RoundedCornerShape(18.dp)
