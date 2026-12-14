package io.ymusic.ui.accounts

import io.ymusic.settings.SettingsStore

/**
 * The app preferences one device can hand another: look, Home, menus, player, playback, Android Auto, Auto DJ,
 * smart downloads and playlists. Accounts travel on their own; what belongs to this device (its id, pairings,
 * folders, download location, update and telemetry state, where the user left each screen) never does.
 */
internal object SettingsTransfer {
    private val prefixes = listOf(
        "theme.", "captions.", "home.layout", "home.quick_mixes", "home.size", "home.spacing", "swipe.", "menu.",
        "player.", "covers.", "downloads.smart", "download.quickPreset", "playback.", "autodj.", "auto.",
        "lyrics.karaoke", "lyrics.translate", "smart_playlists", "overview.autoPlay", "desktop.windowButtonsRight",
        "desktop.windowRoundedCorners", "server.streamKbps", "server.scrobble", "server.queueSync", "sync.interval", "sync.mode",
    )
    private val exact = setOf("app.uiLanguage", "app.theme", "connect.syncHistory")
    private val excluded = setOf("player.volume", "player.loopMode", "player.shuffle", "playback.sleepTimerMinutes")

    fun transferable(key: String): Boolean =
        key !in excluded && (key in exact || prefixes.any { key == it.trimEnd('.') || key.startsWith(it) })

    fun collect(store: SettingsStore): Map<String, String> = store.snapshot().filterKeys(::transferable)

    suspend fun apply(store: SettingsStore, values: Map<String, String>) {
        values.filterKeys(::transferable).forEach { (key, value) -> store.putString(key, value) }
    }
}
