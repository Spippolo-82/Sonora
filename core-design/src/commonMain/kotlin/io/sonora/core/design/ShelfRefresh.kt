package io.sonora.core.design

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** The shelves of one screen: which kept showing saved content after their refresh failed, and a retry for all. */
class ShelfRefresh {
    var attempt by mutableIntStateOf(0)
    val stale = mutableStateMapOf<String, Unit>()
}

val LocalShelfRefresh = staticCompositionLocalOf<ShelfRefresh?> { null }

/**
 * A shelf's content: the saved one at once, then the fresh one; [error] only when there is nothing to show, [stale]
 * while the saved content stays because it could not refresh.
 */
class SavedLoad<T>(val value: T?, val error: Throwable?, val stale: Boolean)
