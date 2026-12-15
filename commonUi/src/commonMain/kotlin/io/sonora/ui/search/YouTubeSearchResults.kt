package io.sonora.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.TabPill
import io.sonora.ui.youtube.ExploreFeed
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFilterGroup
import io.ymusic.dynamicengine.yt.YtFilterOption
import io.ymusic.ui.Pager
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.resources.cd_filter
import io.ymusic.ui.resources.search_all
import io.ymusic.ui.resources.search_filters_reset
import io.ymusic.ui.resources.search_no_results
import io.ymusic.ui.resources.search_youtube_filters
import org.jetbrains.compose.resources.stringResource

/** YouTube's full results inside Search: its kinds as pills over the results, drawn as the YouTube home draws a feed. */
@Composable
internal fun YouTubeSearchResults(
    search: YouTubeSearch,
    coordinator: PlaybackCoordinator,
    onOpen: (YtFeedItem) -> Unit,
    onDeeplink: (String, String?) -> Unit,
) {
    val state by search.pager.state.collectAsStateWithLifecycle()
    val groups = (state as? Pager.State.Ready)?.filterGroups.orEmpty()
    val types = search.typeGroup(groups)
    ExploreFeed(
        search.pager,
        coordinator,
        emptyMessage = stringResource(Res.string.search_no_results),
        onOpen = onOpen,
        listState = search.listState,
        onDeeplink = onDeeplink,
        topContent = { types?.let { group -> TypePills(group) { search.filter(it) } } ?: Spacer(Modifier.height(1.dp)) },
    )
}

/** The filter button beside the field while YouTube's results show, dotted while a filter is on. */
@Composable
internal fun YouTubeFilterButton(search: YouTubeSearch, onClick: () -> Unit) {
    val state by search.pager.state.collectAsStateWithLifecycle()
    if ((state as? Pager.State.Ready)?.filterGroups.isNullOrEmpty()) return
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.padding(start = 8.dp).size(40.dp)) {
        BadgedBox(badge = { if (search.filterParams != null) Badge() }) {
            Icon(Symbols.Default.Tune, stringResource(Res.string.cd_filter))
        }
    }
}

@Composable
private fun TypePills(group: YtFilterGroup, onFilter: (String?) -> Unit) {
    val none = group.options.none { it.selected }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "all") { TabPill(stringResource(Res.string.search_all), selected = none) { if (!none) onFilter(null) } }
        items(group.options, key = { it.label }) { option ->
            TabPill(option.label, selected = option.selected) { option.params?.let(onFilter) }
        }
    }
}

/** The other filter groups YouTube offers for the results, one tap re-searching with that filter. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun YouTubeFilterSheet(search: YouTubeSearch, onDismiss: () -> Unit) {
    val state by search.pager.state.collectAsStateWithLifecycle()
    val all = (state as? Pager.State.Ready)?.filterGroups.orEmpty()
    val types = search.typeGroup(all)
    val groups = all.filter { it != types }
    fun pick(option: YtFilterOption) {
        option.params?.let { search.filter(it) }
        onDismiss()
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp)) {
            Text(
                stringResource(Res.string.search_youtube_filters),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            groups.forEach { group ->
                Text(
                    group.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.options.forEach { option ->
                        FilterChip(
                            selected = option.selected,
                            onClick = { pick(option) },
                            enabled = !option.disabled,
                            label = { Text(option.label) },
                            leadingIcon = if (option.selected) {
                                { Icon(Symbols.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        search.filter(null)
                        onDismiss()
                    },
                    enabled = search.filterParams != null,
                ) { Text(stringResource(Res.string.search_filters_reset)) }
                Box(Modifier.size(8.dp))
                Button(onClick = onDismiss) { Text(stringResource(Res.string.cd_close)) }
            }
        }
    }
}

/** YouTube's "Type" group while no filter is on: its options filter by type alone, the same in every language. */
internal fun isTypeGroup(group: YtFilterGroup): Boolean {
    val params = group.options.mapNotNull { it.params }
    return params.isNotEmpty() && params.all { it.startsWith(TYPE_PARAMS) }
}

private const val TYPE_PARAMS = "EgIQ"
