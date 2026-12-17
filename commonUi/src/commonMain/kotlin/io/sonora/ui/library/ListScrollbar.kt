package io.sonora.ui.library

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A bar showing where [state] is scrolled, to drag with a mouse; drawn on the desktop only. */
@Composable
internal expect fun ListScrollbar(state: LazyGridState, modifier: Modifier = Modifier)
