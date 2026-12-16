package io.sonora.core.design

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

/** Height of the mini player overlaid on the screens' bottom edge (0 when hidden or docked below them):
 *  scrolling content adds it as bottom padding so its last rows can scroll clear of the bar. */
val LocalMiniPlayerInset = compositionLocalOf { 0.dp }
