package io.sonora.ui.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.ui.icons.Symbols

/**
 * One row of a grouped list (a tile of `SegmentedList`): a [lead] (by default [icon] in a tonal circle), the title
 * over its [supporting] line, then [trailing]; the whole row opens [onClick]. [titleColor] marks a destructive row.
 */
@Composable
internal fun ListTile(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    icon: ImageVector? = null,
    lead: (@Composable () -> Unit)? = icon?.let { { ListTileIcon(it) } },
    trailing: (@Composable () -> Unit)? = null,
    titleColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        lead?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = ListTileTitleStyle, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (supporting != null) {
                Text(supporting, style = ListTileSupportingStyle)
            }
        }
        trailing?.invoke()
    }
}

/** A tile's icon in a 40 dp tonal circle. */
@Composable
internal fun ListTileIcon(icon: ImageVector) {
    Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

/** A tile's drawable icon in the same tonal circle. */
@Composable
internal fun ListTileIcon(icon: Painter) {
    Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

/** The trailing chevron of a tile that opens a page. */
@Composable
internal fun ListTileChevron() {
    Icon(Symbols.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The heading of a group of tiles in a sheet, lined up with the tiles' text. */
@Composable
internal fun SheetSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall.copy(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold),
        modifier = Modifier.semantics { heading() }.padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 8.dp),
    )
}

/** A tile's title, for rows that lay a tile out themselves (a slider, chips under the text). */
internal val ListTileTitleStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)

/** A tile's supporting line. */
internal val ListTileSupportingStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
