package io.ymusic.ui.connect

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
import io.ymusic.ui.expressivePressShape
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.connect_send
import io.ymusic.ui.resources.connect_take
import org.jetbrains.compose.resources.stringResource

/**
 * Listen there and listen here as two tiles drawn as where the music goes: this phone to the other device, and back.
 * Either is left out when null; [from] is what "listen here" takes the music from.
 */
@Composable
internal fun ListenButtons(
    onSend: (() -> Unit)?,
    onTake: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    from: ImageVector = Symbols.Outlined.Speaker,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        onSend?.let { ListenTile(Symbols.Outlined.PhoneAndroid, from, stringResource(Res.string.connect_send), primary = true, enabled, it) }
        onTake?.let { ListenTile(from, Symbols.Outlined.PhoneAndroid, stringResource(Res.string.connect_take), primary = false, enabled, it) }
    }
}

@Composable
private fun ListenTile(source: ImageVector, target: ImageVector, label: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = expressivePressShape(interaction, rest = 16.dp, pressed = 10.dp)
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
        Icon(Symbols.Default.ChevronRight, null, Modifier.size(12.dp), tint = content.copy(alpha = 0.6f))
        Icon(target, null, Modifier.size(18.dp), tint = content)
    }
}
