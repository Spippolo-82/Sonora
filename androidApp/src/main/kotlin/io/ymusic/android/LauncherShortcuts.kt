package io.ymusic.android

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.sonora.ui.shortcuts.AppShortcut
import io.sonora.ui.shortcuts.AppShortcuts

/** The entries a long press on the app's icon shows; each opens [MainActivity] with its action. */
internal object LauncherShortcuts {
    private const val ACTION_RESUME = "io.ymusic.android.shortcut.RESUME"
    private const val ACTION_SHUFFLE = "io.ymusic.android.shortcut.SHUFFLE"
    private const val ACTION_FAVORITES = "io.ymusic.android.shortcut.FAVORITES"
    private const val ACTION_SEARCH = "io.ymusic.android.shortcut.SEARCH"

    private class Entry(val id: String, val action: String, val label: Int, val icon: Int)

    private val entries = listOf(
        Entry("resume", ACTION_RESUME, R.string.shortcut_resume, R.drawable.ic_shortcut_resume),
        Entry("shuffle", ACTION_SHUFFLE, R.string.shortcut_shuffle, R.drawable.ic_shortcut_shuffle),
        Entry("favorites", ACTION_FAVORITES, R.string.shortcut_favorites, R.drawable.ic_shortcut_favorites),
        Entry("search", ACTION_SEARCH, R.string.shortcut_search, R.drawable.ic_shortcut_search),
    )

    fun publish(context: Context) {
        val shortcuts = entries.mapIndexed { rank, entry ->
            ShortcutInfoCompat.Builder(context, entry.id)
                .setShortLabel(context.getString(entry.label))
                .setIcon(IconCompat.createWithResource(context, entry.icon))
                .setIntent(Intent(context, MainActivity::class.java).setAction(entry.action))
                .setRank(rank)
                .build()
        }
        ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
    }

    /** True when [intent] was a shortcut's, now handed on. */
    fun handle(context: Context, intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        if (entries.none { it.action == action }) return false
        // Reopened from Recents: the task's original intent comes back, already handled.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return true
        when (action) {
            ACTION_RESUME ->
                ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java).setAction(ACTION_WIDGET_PLAY))
            ACTION_SHUFFLE -> AppShortcuts.request(AppShortcut.ShuffleLibrary)
            ACTION_FAVORITES -> AppShortcuts.request(AppShortcut.Favorites)
            ACTION_SEARCH -> AppShortcuts.request(AppShortcut.Search)
        }
        return true
    }
}
