package io.sonora.ui.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.ymusic.ui.ChecklistStyle
import io.ymusic.ui.DialogPrimaryButton
import io.ymusic.ui.ElevatedBarDialog
import io.ymusic.ui.ReorderableChecklist
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_done
import io.ymusic.ui.resources.home_drag_hint
import io.ymusic.ui.resources.sound_reset
import org.jetbrains.compose.resources.stringResource

/**
 * A sheet arranging a list, as the Home's layout sheet does: each row's drag handle, icon, title and switch, the row's
 * own [details] under it, Reset at the head when there is [onReset], Done at the foot. Every change is saved at once.
 */
@Composable
internal fun <T> ArrangeSheet(
    title: String,
    entries: List<T>,
    key: (T) -> Any,
    shown: (T) -> Boolean,
    withShown: (T, Boolean) -> T,
    onChange: (List<T>) -> Unit,
    onDismiss: () -> Unit,
    hint: String? = null,
    onReset: (() -> Unit)? = null,
    locked: (T) -> Boolean = { false },
    icon: (@Composable (T) -> Painter?)? = null,
    subline: (@Composable (T) -> Unit)? = null,
    details: (@Composable (T) -> Unit)? = null,
    label: @Composable (T) -> String,
) {
    ElevatedBarDialog(
        title = title,
        onDismiss = onDismiss,
        canScrollBackward = false,
        canScrollForward = false,
        titleAction = onReset?.let { reset -> { TextButton(onClick = reset) { Text(stringResource(Res.string.sound_reset)) } } },
        buttons = { DialogPrimaryButton(stringResource(Res.string.home_done), onClick = onDismiss) },
    ) {
        ReorderableChecklist(
            entries = entries,
            key = key,
            shown = shown,
            withShown = withShown,
            onChange = onChange,
            modifier = Modifier.padding(horizontal = 12.dp),
            header = {
                Column {
                    hint?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    SheetSectionLabel(stringResource(Res.string.home_drag_hint).replaceFirstChar { it.titlecase() })
                }
            },
            details = details,
            locked = locked,
            style = ChecklistStyle.Switch,
            maxHeight = Dp.Infinity,
        ) { entry ->
            val faded = Modifier.alpha(if (shown(entry)) 1f else 0.5f)
            icon?.invoke(entry)?.let { painter ->
                Box(
                    faded.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painter, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(label(entry), style = ListTileTitleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = faded)
                subline?.invoke(entry)
            }
        }
    }
}

/** The line under a row of an [ArrangeSheet] naming its option, toggling the [ArrangeDetails] that change it. */
@Composable
internal fun ArrangeOptionLine(text: String, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onToggle).padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        Icon(
            Symbols.Default.ExpandMore,
            null,
            Modifier.size(16.dp).graphicsLayer { rotationZ = if (open) 180f else 0f },
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** A row's own options in an [ArrangeSheet], in a card under it. */
@Composable
internal fun ArrangeDetails(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 48.dp, end = 8.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}
