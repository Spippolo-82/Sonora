package io.ymusic.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/** A chip's drawn insets; with [ChipTextSize] the pill draws ~32dp tall. */
internal val ChipPaddingHorizontal = 12.dp
internal val ChipPaddingVertical = 7.dp

/** The start inset of a chip that leads with an icon. */
internal val ChipIconPaddingStart = 10.dp

/** Tap reach above and below the drawn pill: ~40dp tall targets without taking more room. */
private val ChipTapOverhang = 4.dp

internal fun Modifier.chipPadding(leadingIcon: Boolean = false): Modifier = padding(
    start = if (leadingIcon) ChipIconPaddingStart else ChipPaddingHorizontal,
    end = ChipPaddingHorizontal,
    top = ChipPaddingVertical,
    bottom = ChipPaddingVertical,
)

/**
 * The clickable around a chip, reaching [ChipTapOverhang] past the pill above and below. [content]
 * draws the pill and applies the given modifier after its clip — it carries the press/hover indication.
 * A null [onClick] lays the pill out plain. A non-null [selected] is the chip's choice state for
 * screen readers.
 */
@Composable
internal fun ChipTapArea(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    selected: Boolean? = null,
    content: @Composable (indication: Modifier) -> Unit,
) {
    if (onClick == null) {
        Box(modifier, propagateMinConstraints = true) { content(Modifier) }
        return
    }
    Box(modifier.bleed(0.dp, ChipTapOverhang), propagateMinConstraints = true) {
        Box(
            Modifier
                .clickable(interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier)
                .padding(vertical = ChipTapOverhang),
            propagateMinConstraints = true,
        ) {
            content(Modifier.indication(interactionSource, LocalIndication.current))
        }
    }
}

/** Lays the content out [horizontal]/[vertical] smaller on each side than it measures, so its padding
 *  overhangs the neighbours instead of pushing them; touches on the overhang still reach it. */
internal fun Modifier.bleed(horizontal: Dp, vertical: Dp): Modifier = layout { measurable, constraints ->
    val h = horizontal.roundToPx()
    val v = vertical.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * h, vertical = 2 * v))
    layout(placeable.width - 2 * h, placeable.height - 2 * v) { placeable.place(-h, -v) }
}

/** M3 filter chips' corners. */
internal val ChipShape = RoundedCornerShape(10.dp)

/** An M3 filter chip's ground: a tonal fill when [selected], else an [outline]. */
@Composable
internal fun Modifier.chipSurface(selected: Boolean, outline: Color = DesignColors.OutlineSoft): Modifier {
    val fill by animateColorAsState(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, label = "chipFill")
    return clip(ChipShape).background(fill).then(if (selected) Modifier else Modifier.border(1.dp, outline, ChipShape))
}

/** Text and icons on a [chipSurface]. */
@Composable
internal fun chipContentColor(selected: Boolean, unselected: Color = DesignColors.Ink): Color =
    if (selected) MaterialTheme.colorScheme.onPrimaryContainer else unselected

/** The app's filter chip: [chipSurface] with a check while [selected] unless it leads with its own [icon]. */
@Composable
internal fun AppChip(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    loading: Boolean = false,
    /** Cuts a long [label] short; only where the width is bounded, never in a scrolling row. */
    shrinks: Boolean = false,
    onClick: () -> Unit,
) {
    val content = chipContentColor(selected)
    val leading = icon ?: io.ymusic.ui.icons.Symbols.Default.Check.takeIf { selected }
    ChipTapArea(onClick, selected = selected) { indication ->
        androidx.compose.foundation.layout.Row(
            Modifier.chipSurface(selected).then(indication).chipPadding(leadingIcon = leading != null || loading),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(DesignSpacing.Space4),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            if (loading) {
                PageLoadingIndicator(Modifier.size(14.dp), color = content)
            } else if (leading != null) {
                androidx.compose.material3.Icon(leading, null, Modifier.size(16.dp), tint = content)
            }
            androidx.compose.material3.Text(
                label,
                if (shrinks) Modifier.weight(1f, fill = false) else Modifier,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style = androidx.compose.ui.text.TextStyle(fontSize = ChipTextSize, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = content),
            )
            if (trailingIcon != null) androidx.compose.material3.Icon(trailingIcon, null, Modifier.size(16.dp), tint = content)
        }
    }
}
