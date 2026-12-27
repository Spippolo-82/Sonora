package io.sonora.ui.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.ServerSong
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_download
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_shuffle
import org.jetbrains.compose.resources.stringResource

/** Play, Shuffle and Download over a list of songs. */
@Composable
internal fun PlayActions(
    songs: () -> List<ServerSong>?,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    onDownload: ((List<ServerSong>) -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(onClick = { songs()?.takeIf { it.isNotEmpty() }?.let { onPlay(it, 0, false) } }, modifier = Modifier.weight(1f)) {
            Icon(Symbols.Default.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.nd_play_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(onClick = { songs()?.takeIf { it.isNotEmpty() }?.let { onPlay(it, it.indices.random(), true) } }, modifier = Modifier.weight(1f)) {
            Icon(Symbols.Default.Shuffle, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.nd_shuffle), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onDownload != null) {
            IconButton(onClick = { songs()?.takeIf { it.isNotEmpty() }?.let(onDownload) }) {
                Icon(Symbols.Outlined.Download, stringResource(Res.string.nd_download))
            }
        }
    }
}

internal val WIDE_DETAIL = 720.dp
internal val WIDE_ALBUM_TILE = 190.dp
