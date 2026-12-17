package io.sonora.ui.library

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal actual fun ListScrollbar(state: LazyGridState, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    VerticalScrollbar(
        rememberScrollbarAdapter(state),
        modifier,
        style = LocalScrollbarStyle.current.copy(unhoverColor = ink.copy(alpha = 0.35f), hoverColor = ink.copy(alpha = 0.7f)),
    )
}
