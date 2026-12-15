package io.sonora.ui.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.ui.ArtImage
import io.ymusic.ui.ItemMarkState
import io.ymusic.ui.MarkRow
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols

/** One quick action of a ⋮ sheet, drawn as a tonal tile. */
internal class ActionTile(val painter: Painter, val label: String, val enabled: Boolean = true, val onClick: () -> Unit)

/** Quick actions a ⋮ sheet shows as tiles before its rows. */
internal const val ActionTilesPerRow = 4

/** The head of every ⋮ sheet: the cover, the title over its [subtitle], then the item's stars and heart. */
@Composable
internal fun ActionSheetHeader(title: String, subtitle: String?, art: String?, showArt: Boolean, mark: ItemMarkState?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showArt) {
            val shape = RoundedCornerShape(12.dp)
            Box(Modifier.padding(end = 16.dp).size(56.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                ArtImage(art, shape) { ThumbPlaceholder(Symbols.Default.MusicNote, 26.dp) }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    mark?.let { MarkRow(it, Modifier.padding(horizontal = 12.dp)) }
}

/** A ⋮ sheet's quick actions, [ActionTilesPerRow] tonal tiles to a row. */
@Composable
internal fun ActionTiles(tiles: List<ActionTile>, onDismiss: () -> Unit) {
    tiles.chunked(ActionTilesPerRow).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { tile -> ActionTileButton(tile, Modifier.weight(1f), onDismiss) }
            repeat(ActionTilesPerRow - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ActionTileButton(tile: ActionTile, modifier: Modifier, onDismiss: () -> Unit) {
    Column(
        modifier.clip(MaterialTheme.shapes.large)
            .clickable(enabled = tile.enabled, role = Role.Button) {
                onDismiss()
                tile.onClick()
            }
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .alpha(if (tile.enabled) 1f else 0.38f)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tile.painter, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Text(
            tile.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
