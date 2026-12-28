package io.sonora.ui.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.ymusic.ui.DesignColors

/** True inside a [SonoraSheet]'s action row: the dialog buttons draw as full M3 buttons there. */
internal val LocalSheetActions = staticCompositionLocalOf { false }

/**
 * The app's sheet from the bottom: drag handle, the [SheetHeader] when there is a [title], the [body], then [actions]
 * sharing the width at the end. With [dismissible] false (a draft, an update prompt) neither a tap outside nor a swipe
 * down closes it; Back still does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SonoraSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    icon: Painter? = null,
    titleAction: (@Composable () -> Unit)? = null,
    dismissible: Boolean = true,
    actions: (@Composable RowScope.() -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = { dismissible || it != SheetValue.Hidden },
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = DesignColors.Surface) {
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            if (title != null) SheetHeader(title, subtitle, icon, titleAction)
            Column(Modifier.weight(1f, fill = false)) { body() }
            if (actions != null) SheetActions(actions)
        }
    }
}

/** A sheet's head: [icon] in a tonal circle, the title over its [subtitle], and an optional [action] at the end. */
@Composable
internal fun SheetHeader(title: String, subtitle: String? = null, icon: Painter? = null, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = if (action != null) 12.dp else 24.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (icon != null) {
            Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
        }
        action?.invoke()
    }
}

/** A sheet's buttons at its foot, sharing the width equally, the main one last. */
@Composable
internal fun SheetActions(content: @Composable RowScope.() -> Unit) {
    CompositionLocalProvider(LocalSheetActions provides true) {
        Layout(
            content = { EqualWidthScope.content() },
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp),
        ) { measurables, constraints ->
            val gap = 8.dp.roundToPx()
            val count = measurables.size.coerceAtLeast(1)
            val width = ((constraints.maxWidth - gap * (count - 1)) / count).coerceAtLeast(0)
            val minHeight = 48.dp.roundToPx()
            val placeables = measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width, minHeight = minHeight)) }
            val height = placeables.maxOfOrNull { it.height } ?: 0
            layout(constraints.maxWidth, height) {
                placeables.forEachIndexed { index, placeable ->
                    placeable.place(index * (width + gap), (height - placeable.height) / 2)
                }
            }
        }
    }
}

// Hack: the dialogs hand their buttons over as a RowScope lambda; SheetActions lays them out itself, so the row
// modifiers they could use have nothing to do.
private object EqualWidthScope : RowScope {
    override fun Modifier.weight(weight: Float, fill: Boolean): Modifier = this

    override fun Modifier.align(alignment: Alignment.Vertical): Modifier = this

    override fun Modifier.alignBy(alignmentLine: HorizontalAlignmentLine): Modifier = this

    override fun Modifier.alignByBaseline(): Modifier = this

    override fun Modifier.alignBy(alignmentLineBlock: (Measured) -> Int): Modifier = this
}

/** One option of a single choice in a sheet: a tile of a grouped list, rounded at the group's ends, with its radio. */
@Composable
internal fun SheetChoiceRow(label: String, selected: Boolean, index: Int, count: Int, supporting: String? = null, onClick: () -> Unit) {
    val outer = 20.dp
    val inner = 6.dp
    val shape = RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 1.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 12.dp).padding(end = 8.dp)) {
            Text(label, style = ListTileTitleStyle, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            if (supporting != null) Text(supporting, style = ListTileSupportingStyle, modifier = Modifier.padding(top = 2.dp))
        }
        RadioButton(selected = selected, onClick = null)
    }
}
