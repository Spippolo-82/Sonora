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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.settingsHighlight
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.plainTextClipEntry
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.copy
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * One row of a grouped list (a tile of `SegmentedList`): a [lead] (by default [icon] in a tonal circle), the title
 * over its [supporting] line (an [overline] above it says where the row lives), then [trailing]; the whole row opens
 * [onClick]. [titleColor] marks a destructive row.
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
    supportingColor: Color = Color.Unspecified,
    overline: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth()
            .settingsHighlight(title)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        lead?.invoke()
        Column(Modifier.weight(1f)) {
            if (overline != null) {
                Text(overline, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 2)
            }
            Text(title, style = ListTileTitleStyle, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (supporting != null) {
                Text(supporting, style = ListTileSupportingStyle, color = supportingColor)
            }
        }
        trailing?.invoke()
    }
}

/** A tile with a switch, toggled by the whole row; while not [enabled] it shows its state and takes no tap. */
@Composable
internal fun ToggleTile(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    ListTile(
        title,
        modifier = modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        supporting = supporting,
        icon = icon,
        trailing = { CompactSwitch(checked, enabled = enabled) },
    )
}

/** A tile led by a checkbox, ticked by the whole row; while not [enabled] it shows its state and takes no tap. */
@Composable
internal fun CheckTile(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    overline: String? = null,
    supporting: String? = null,
    enabled: Boolean = true,
) {
    ListTile(
        title,
        modifier = modifier.toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
        supporting = supporting,
        lead = { Checkbox(checked = checked, onCheckedChange = null, enabled = enabled) },
        overline = overline,
    )
}

/** A tile whose value is a [code] to compare by eye (a fingerprint), in fixed-width type; [copyable] adds the copy button. */
@Composable
internal fun CodeTile(title: String, code: String, modifier: Modifier = Modifier, icon: ImageVector? = null, copyable: Boolean = false) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = if (copyable) 4.dp else 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        icon?.let { ListTileIcon(it) }
        Column(Modifier.weight(1f)) {
            Text(title, style = ListTileTitleStyle)
            Text(code, style = ListTileSupportingStyle.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.padding(top = 2.dp))
        }
        if (copyable) {
            IconButton(onClick = { scope.launch { clipboard.setClipEntry(plainTextClipEntry(code)) } }) {
                Icon(Symbols.Outlined.ContentCopy, stringResource(Res.string.copy), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
