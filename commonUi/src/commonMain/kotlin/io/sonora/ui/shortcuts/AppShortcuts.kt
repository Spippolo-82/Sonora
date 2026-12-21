package io.sonora.ui.shortcuts

import kotlinx.coroutines.flow.MutableStateFlow

/** What a launcher shortcut asks of the app, held until the screen that answers it is up. */
enum class AppShortcut { ShuffleLibrary, Favorites, Search }

object AppShortcuts {
    val pending = MutableStateFlow<AppShortcut?>(null)

    fun request(shortcut: AppShortcut) {
        pending.value = shortcut
    }

    internal fun done(shortcut: AppShortcut) {
        pending.compareAndSet(shortcut, null)
    }
}
