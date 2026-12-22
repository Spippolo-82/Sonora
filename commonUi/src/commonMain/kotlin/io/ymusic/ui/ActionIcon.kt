package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A small icon action: the glyph centered in a [hitSize] circular hover/press target — the standard
 * is a 24dp glyph with 8dp around it (40dp).
 */
@Composable
fun ActionIcon(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
    tint: Color = DesignColors.InkMuted,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    ActionIconBox(
        modifier,
        Modifier.a11yActionLabel(contentDescription)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        hitSize,
        contentDescription,
    ) {
        Icon(icon, null, Modifier.size(iconSize), tint = tint)
    }
}

@Composable
fun ActionIcon(
    painter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
    tint: Color = DesignColors.InkMuted,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    ActionIconBox(
        modifier,
        Modifier.a11yActionLabel(contentDescription)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        hitSize,
        contentDescription,
    ) {
        Icon(painter, null, Modifier.size(iconSize), tint = tint)
    }
}

/** An on/off [ActionIcon]. Keep [contentDescription] fixed — screen readers announce [checked] themselves. */
@Composable
fun ToggleActionIcon(
    icon: ImageVector,
    contentDescription: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
    tint: Color = DesignColors.InkMuted,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    ActionIconBox(
        modifier,
        Modifier.a11yActionLabel(contentDescription)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        hitSize,
        contentDescription,
    ) {
        Icon(icon, null, Modifier.size(iconSize), tint = tint)
    }
}

/** With a pointer and no touch, hovering shows [label] as a tooltip: an icon alone does not say what it does. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionIconBox(
    modifier: Modifier,
    interaction: Modifier,
    hitSize: Dp,
    label: String?,
    content: @Composable () -> Unit,
) {
    if (label != null && !platformUsesTouch) {
        // The caller's modifier sits on a node of our own: TooltipBox's outermost layout does not carry it, so
        // alignment and weight would never reach the parent.
        Box(modifier) {
            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                tooltip = { PlainTooltip { Text(label) } },
                state = rememberTooltipState(),
            ) {
                ActionIconContent(Modifier, interaction, hitSize, content)
            }
        }
    } else {
        ActionIconContent(modifier, interaction, hitSize, content)
    }
}

@Composable
private fun ActionIconContent(modifier: Modifier, interaction: Modifier, hitSize: Dp, content: @Composable () -> Unit) {
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .size(hitSize)
            .clip(CircleShape)
            .then(interaction),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** [content] with [label] as a tooltip on hover, where there is a pointer and no touch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PointerTooltip(label: String, content: @Composable () -> Unit) {
    if (platformUsesTouch) return content()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        content = content,
    )
}
