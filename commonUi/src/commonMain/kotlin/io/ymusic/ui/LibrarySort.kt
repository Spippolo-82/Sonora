package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.ui.library.LibrarySubToolbarHeight
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.arrange_songs
import io.ymusic.ui.resources.cd_sort_ascending
import io.ymusic.ui.resources.cd_sort_descending
import io.ymusic.ui.strings.StringResource
import io.ymusic.ui.strings.stringResource
import kotlinx.coroutines.flow.drop

/** One sort choice: a localized [label] and the ascending [comparator] it sorts by. A non-[directional]
 *  option (a list's own manual order) ignores the direction toggle. */
internal class SortOption<T>(
    val label: StringResource,
    val comparator: Comparator<T>,
    val directional: Boolean = true,
    /** Arranges the list itself, given whether descending, where [comparator] cannot. */
    val arrange: ((List<T>, Boolean) -> List<T>)? = null,
)

/** The selected sort option (index into a tab's options) + direction, persisted per list. */
internal class SortState(index: Int = 0, descending: Boolean = false) {
    var index by mutableStateOf(index)
    var descending by mutableStateOf(descending)

    fun <T> sort(items: List<T>, options: List<SortOption<T>>): List<T> {
        val option = options.getOrElse(index) { options.first() }
        option.arrange?.let { return it(items, descending) }
        val sorted = items.sortedWith(option.comparator)
        return if (descending && option.directional) sorted.asReversed() else sorted
    }

    fun encode(): String = "$index,${if (descending) 1 else 0}"

    companion object {
        fun decode(raw: String, defaultIndex: Int = 0): SortState {
            val parts = raw.split(',')
            val index = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it >= 0 } ?: return SortState(defaultIndex)
            return SortState(index, parts.getOrNull(1) == "1")
        }
    }
}

@Composable
internal fun rememberSortState(id: String, settings: SettingsStore, defaultIndex: Int = 0): SortState {
    val setting = remember(id) { AppSettings.librarySort(id) }
    val state = remember(id, settings) { SortState.decode(settings.flow(setting).value, defaultIndex) }
    LaunchedEffect(state) {
        snapshotFlow { state.encode() }.drop(1).collect { settings.put(setting, it) }
    }
    return state
}

/** A full-width row with the [SortControl] at the start and [trailing] buttons at the end. */
@Composable
internal fun SortBar(
    labels: List<StringResource>,
    state: SortState,
    modifier: Modifier = Modifier,
    descendingFirst: Set<Int> = emptySet(),
    /** Right after the order, as a filter. */
    beside: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().height(LibrarySubToolbarHeight).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f, fill = false)) { SortControl(labels, state, descendingFirst = descendingFirst, shrinks = true) }
            beside?.invoke()
        }
        trailing?.invoke()
    }
}

/** The sort control: a chip naming the current key (tap → menu) + a direction toggle. Picking the
 *  current key in the menu flips direction; picking another selects it ascending. With [onArrange], the
 *  option at [manualIndex] is the list's manual order: picking it selects it and opens the arranger,
 *  and while it is selected an edit icon (which also opens it) replaces the direction toggle; that menu
 *  shows no check marks. */
@Composable
internal fun SortControl(
    labels: List<StringResource>,
    state: SortState,
    manualIndex: Int = -1,
    onArrange: (() -> Unit)? = null,
    /** The options offered, in the menu's order; null offers every label. */
    offered: List<Int>? = null,
    /** A shorter name for the chip, by option. */
    chipLabels: Map<Int, StringResource> = emptyMap(),
    /** The options picked descending first (newest, most). */
    descendingFirst: Set<Int> = emptySet(),
    /** Cuts a long name short; only where the width is bounded. */
    shrinks: Boolean = false,
) {
    val manual = onArrange != null && state.index == manualIndex
    val shown = state.index.takeIf { offered == null || it in offered } ?: offered?.firstOrNull() ?: 0
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(if (shrinks) Modifier.weight(1f, fill = false) else Modifier) {
            AppChip(
                stringResource(chipLabels[shown] ?: labels.getOrElse(shown) { labels.first() }),
                selected = true,
                icon = Symbols.AutoMirrored.Filled.Sort,
                trailingIcon = Symbols.Default.KeyboardArrowDown,
                shrinks = shrinks,
            ) { open = true }
            AppDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                (offered ?: labels.indices.toList()).forEach { i ->
                    val label = labels[i]
                    DropdownMenuItem(
                        text = { Text(stringResource(label)) },
                        leadingIcon = if (onArrange != null) {
                            null
                        } else {
                            {
                                if (i == shown) Icon(Symbols.Default.Check, null, Modifier.size(18.dp), tint = DesignColors.Accent)
                            }
                        },
                        onClick = {
                            when {
                                onArrange != null && i == manualIndex -> {
                                    state.index = i
                                    state.descending = false
                                    onArrange()
                                }
                                i == state.index -> state.descending = !state.descending
                                else -> {
                                    state.index = i
                                    state.descending = i in descendingFirst
                                }
                            }
                            open = false
                        },
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (manual) {
            SortRoundButton(Symbols.Outlined.Edit, stringResource(Res.string.arrange_songs)) { onArrange?.invoke() }
        } else {
            SortRoundButton(
                if (state.descending) Symbols.Default.ArrowDownward else Symbols.Default.ArrowUpward,
                stringResource(if (state.descending) Res.string.cd_sort_descending else Res.string.cd_sort_ascending),
            ) { state.descending = !state.descending }
        }
    }
}

/** A round tonal button beside a sort or filter chip (direction, arrange, grid or list). */
@Composable
internal fun SortRoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    androidx.compose.material3.FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(icon, label, Modifier.size(20.dp))
    }
}
