package io.sonora.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** What a [HandoffTiles] pair draws: [here] is this device, [there] where the music goes, [arrow] between them. */
class HandoffIcons(val here: ImageVector, val there: ImageVector, val arrow: ImageVector)

/**
 * Listen there and listen here as two tiles drawn as where the music goes: from [HandoffIcons.here] to
 * [HandoffIcons.there], and back. Either is left out when null.
 */
@Composable
fun HandoffTiles(
    icons: HandoffIcons,
    sendLabel: String,
    takeLabel: String,
    onSend: (() -> Unit)?,
    onTake: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        onSend?.let { HandoffTile(icons.here, icons.there, icons.arrow, sendLabel, primary = true, enabled, it) }
        onTake?.let { HandoffTile(icons.there, icons.here, icons.arrow, takeLabel, primary = false, enabled, it) }
    }
}

@Composable
private fun HandoffTile(source: ImageVector, target: ImageVector, arrow: ImageVector, label: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = SonoraPressMorph(rest = 16.dp, pressed = 10.dp).shape(interaction)
    val container = if (primary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (primary) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.alpha(if (enabled) 1f else 0.38f).clip(shape).background(container)
            .clickable(interactionSource = interaction, indication = ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(horizontal = 8.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(source, null, Modifier.size(18.dp), tint = content)
        Icon(arrow, null, Modifier.size(12.dp), tint = content.copy(alpha = 0.6f))
        Icon(target, null, Modifier.size(18.dp), tint = content)
    }
}
