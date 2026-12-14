package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_move_down
import io.ymusic.ui.resources.cd_move_up
import org.jetbrains.compose.resources.stringResource

/**
 * An ordered list of switchable entries: a row moves by dragging its handle, or by its arrows from a keyboard or a
 * screen reader, and its check shows or hides it. [onChange] gets every list the user settles on; a drag reports
 * only where it ends. [details] draws under a row, and moves with it.
 */
@Composable
internal fun <T> ReorderableChecklist(
    entries: List<T>,
    key: (T) -> Any,
    shown: (T) -> Boolean,
    withShown: (T, Boolean) -> T,
    onChange: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    details: (@Composable (T) -> Unit)? = null,
    /** A row that always shows: it moves, but its check cannot be cleared. */
    locked: (T) -> Boolean = { false },
    label: @Composable RowScope.(T) -> Unit,
) {
    val state = remember(entries) { mutableStateOf(entries) }
    var list by state
    // The drag handle's gesture outlives recompositions: it must reach the latest list and onChange, not those it started with.
    val current by rememberUpdatedState(state)
    val currentOnChange by rememberUpdatedState(onChange)
    fun commit(next: List<T>) {
        current.value = next
        currentOnChange(next)
    }
    val listState = rememberLazyListState()
    val offset = if (header != null) 1 else 0
    val dragState = rememberReorderDragState(listState, indexOffset = offset) { from, to -> list = list.moved(from, to) }
    LazyColumn(modifier.heightIn(max = 520.dp), state = listState) {
        header?.let { item { it() } }
        itemsIndexed(list, key = { _, entry -> key(entry) }) { index, entry ->
            val dragging = dragState.draggingIndex == index
            Column(
                Modifier
                    .fillMaxWidth()
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging) dragState.dragOffset else 0f }
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = shown(entry), enabled = !locked(entry), role = Role.Checkbox) { on ->
                            commit(list.toMutableList().also { it[index] = withShown(entry, on) })
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val entryKey = key(entry)
                    Icon(
                        Symbols.Default.DragHandle,
                        null,
                        Modifier
                            .padding(start = 4.dp)
                            .size(24.dp)
                            // Keyed by the entry, not its index: a swap moves the row and must not restart the gesture.
                            .pointerInput(dragState, entryKey) {
                                detectDragGestures(
                                    onDragStart = { dragState.start(current.value.indexOfFirst { key(it) == entryKey }) },
                                    onDragEnd = {
                                        dragState.end()
                                        commit(current.value)
                                    },
                                    onDragCancel = {
                                        dragState.end()
                                        commit(current.value)
                                    },
                                ) { change, amount ->
                                    change.consume()
                                    dragState.drag(amount.y)
                                }
                            },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Checkbox(checked = shown(entry), onCheckedChange = null, enabled = !locked(entry))
                    label(entry)
                    IconButton(onClick = { commit(list.moved(index, index - 1)) }, enabled = index > 0) {
                        Icon(Symbols.Default.ArrowUpward, stringResource(Res.string.cd_move_up))
                    }
                    IconButton(onClick = { commit(list.moved(index, index + 1)) }, enabled = index < list.lastIndex) {
                        Icon(Symbols.Default.ArrowDownward, stringResource(Res.string.cd_move_down))
                    }
                }
                details?.invoke(entry)
            }
        }
    }
}

/** One choice among a few, as connected toggle buttons filling the width. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> ConnectedChoice(options: List<T>, selected: T, label: @Composable (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { index, option ->
            ToggleButton(
                checked = option == selected,
                onCheckedChange = { onSelect(option) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

internal fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().also { it.add(to, it.removeAt(from)) }
