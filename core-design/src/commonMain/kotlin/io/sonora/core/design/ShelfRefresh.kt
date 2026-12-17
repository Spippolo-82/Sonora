package io.sonora.core.design

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The shelves of one screen and how their last refresh went, and a retry for all. A shelf that could not refresh
 * keeps its saved content; the screen tells so only when it matters ([showsNotice]): a refresh the user asked for
 * failed ([stale]), or nothing on the screen could refresh at all once every load settled. A failure of a quiet
 * refresh while other shelves did refresh is a passing one and stays unsaid.
 */
class ShelfRefresh {
    /** Every refresh of the whole screen, the user's and the automatic ones. */
    var attempt by mutableIntStateOf(0)

    /** The refreshes the user asked for (Retry, Sync now): their failures are worth telling. */
    var asked by mutableIntStateOf(0)

    /** Shelves showing saved content because a refresh the user asked for failed. */
    val stale = mutableStateMapOf<String, Unit>()
    private val quiet = mutableStateMapOf<String, Unit>()
    private val fresh = mutableStateMapOf<String, Unit>()
    private val loading = mutableStateMapOf<String, Unit>()

    val showsNotice: Boolean
        get() = stale.isNotEmpty() || (quiet.isNotEmpty() && fresh.isEmpty() && loading.isEmpty())

    /** A refresh the user asked for, of every shelf. */
    fun retry() {
        asked++
        attempt++
    }

    /** An app-wide refresh: the user's ([asked]) or an automatic one. */
    fun follow(asked: Boolean) {
        if (asked) retry() else attempt++
    }

    fun loading(key: String) {
        loading[key] = Unit
    }

    /** [key] shows current content: fresh, or saved recently enough to keep. */
    fun refreshed(key: String) {
        loading.remove(key)
        stale.remove(key)
        quiet.remove(key)
        fresh[key] = Unit
    }

    /** [key] kept its saved content after a failed refresh; [asked] when the user asked for that refresh. */
    fun failed(key: String, asked: Boolean) {
        loading.remove(key)
        fresh.remove(key)
        if (asked) stale[key] = Unit else quiet[key] = Unit
    }

    /** [key]'s load ended without a verdict (cancelled, or it had nothing saved to keep). */
    fun settled(key: String) {
        loading.remove(key)
    }
}

val LocalShelfRefresh = staticCompositionLocalOf<ShelfRefresh?> { null }

/**
 * A shelf's content: the saved one at once, then the fresh one; [error] only when there is nothing to show, [stale]
 * while the saved content stays because it could not refresh.
 */
class SavedLoad<T>(val value: T?, val error: Throwable?, val stale: Boolean)
