package io.ymusic.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The settings the YouTube engine's scripts read: scripts YouTube serves run beside them, so they see nothing else. */
val EngineSettingKeys: Set<String> = setOf(AppSettings.uiLanguage.key, AppSettings.stableVolume.key)

/**
 * This store limited to [keys], for a holder that runs code the app did not write. Any other key reads as its
 * default and is never written; [denied] hears of each attempt.
 */
fun SettingsStore.limitedTo(keys: Set<String>, denied: (key: String) -> Unit): SettingsStore = ScopedSettingsStore(this, keys, denied)

private class ScopedSettingsStore(
    private val store: SettingsStore,
    private val keys: Set<String>,
    private val denied: (String) -> Unit,
) : SettingsStore {
    private fun allowed(key: String): Boolean = (key in keys).also { if (!it) denied(key) }

    override fun string(key: String, default: String): StateFlow<String> =
        if (allowed(key)) store.string(key, default) else MutableStateFlow(default)

    override suspend fun putString(key: String, value: String) {
        if (allowed(key)) store.putString(key, value)
    }

    override fun boolean(key: String, default: Boolean): StateFlow<Boolean> =
        if (allowed(key)) store.boolean(key, default) else MutableStateFlow(default)

    override suspend fun putBoolean(key: String, value: Boolean) {
        if (allowed(key)) store.putBoolean(key, value)
    }

    override fun int(key: String, default: Int): StateFlow<Int> =
        if (allowed(key)) store.int(key, default) else MutableStateFlow(default)

    override suspend fun putInt(key: String, value: Int) {
        if (allowed(key)) store.putInt(key, value)
    }

    override suspend fun remove(key: String) {
        if (allowed(key)) store.remove(key)
    }

    override fun snapshot(): Map<String, String> = store.snapshot().filterKeys { it in keys }

    override val startedEmpty: Boolean get() = store.startedEmpty
}
