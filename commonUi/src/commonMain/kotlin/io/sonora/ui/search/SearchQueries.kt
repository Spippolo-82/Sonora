package io.sonora.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ShelfAction
import io.sonora.core.design.ShelfHeader
import io.ymusic.ui.EmptyState
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_insert_query
import io.ymusic.ui.resources.cd_remove_from_history
import io.ymusic.ui.resources.search_clear_history
import io.ymusic.ui.resources.search_empty_hint
import io.ymusic.ui.resources.search_recent
import org.jetbrains.compose.resources.stringResource

/** What an empty field shows: the recent searches, each to search again, take out or copy into the field. */
@Composable
internal fun RecentSearches(recent: List<String>, onPick: (String) -> Unit, onInsert: (String) -> Unit, onForget: (String) -> Unit, onForgetAll: () -> Unit) {
    if (recent.isEmpty()) {
        EmptyState(stringResource(Res.string.search_empty_hint), icon = Symbols.Outlined.Search, onReload = null)
        return
    }
    val clearLabel = stringResource(Res.string.search_clear_history)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
        item(key = "title") {
            ShelfHeader(stringResource(Res.string.search_recent), action = ShelfAction(Symbols.Outlined.Delete, clearLabel, onForgetAll))
        }
        items(recent, key = { it }) { term ->
            QueryRow(Symbols.Outlined.History, AnnotatedString(term), onClick = { onPick(term) }, onInsert = { onInsert(term) }, onRemove = { onForget(term) })
        }
    }
}

@Composable
private fun QueryRow(icon: ImageVector, text: AnnotatedString, onClick: () -> Unit, onInsert: () -> Unit, onRemove: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).background(scheme.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
        }
        Text(text, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (onRemove != null) {
            IconButton(onClick = onRemove) { Icon(Symbols.Default.Close, stringResource(Res.string.cd_remove_from_history), Modifier.size(20.dp), tint = scheme.onSurfaceVariant) }
        }
        IconButton(onClick = onInsert) { Icon(Symbols.Default.NorthWest, stringResource(Res.string.cd_insert_query), Modifier.size(20.dp), tint = scheme.onSurfaceVariant) }
    }
}

/** YouTube's suggestions for what is being typed, as pills under the field: the typed words bold, the rest muted. */
@Composable
internal fun SuggestionPills(suggestions: List<String>, typed: String, onPick: (String) -> Unit) {
    if (suggestions.isEmpty()) return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(suggestions, key = { it }) { suggestion ->
            SuggestionChip(
                onClick = { onPick(suggestion) },
                label = { Text(suggestionText(suggestion, typed, muted), maxLines = 1) },
                icon = { Icon(Symbols.Default.Search, null, Modifier.size(16.dp)) },
            )
        }
    }
}

private fun suggestionText(suggestion: String, typed: String, muted: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    val prefix = typed.trim()
    if (prefix.isNotEmpty() && suggestion.startsWith(prefix, ignoreCase = true)) {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(suggestion.substring(0, prefix.length)) }
        withStyle(SpanStyle(color = muted)) { append(suggestion.substring(prefix.length)) }
    } else {
        append(suggestion)
    }
}
