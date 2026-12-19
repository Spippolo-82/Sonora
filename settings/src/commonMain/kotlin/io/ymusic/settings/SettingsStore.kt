package io.ymusic.settings

import kotlinx.coroutines.flow.StateFlow

/** A tiny typed key-value store. Reads are non-suspending StateFlow views; writes suspend. */
interface SettingsStore {
    fun string(key: String, default: String): StateFlow<String>

    suspend fun putString(key: String, value: String)

    fun boolean(key: String, default: Boolean): StateFlow<Boolean>

    suspend fun putBoolean(key: String, value: Boolean)

    fun int(key: String, default: Int): StateFlow<Int>

    suspend fun putInt(key: String, value: Int)

    /** Deletes [key]; reads fall back to their default. */
    suspend fun remove(key: String)

    /** Every stored key and its value as text. */
    fun snapshot(): Map<String, String>

    /** The store held nothing when it was opened: nothing was ever saved here (a fresh install). */
    val startedEmpty: Boolean

    /** [plain] as a secret is kept inside a stored value: encrypted where the platform has a key store, unchanged elsewhere. */
    fun seal(plain: String): String = plain

    /** What [seal] hid. A value saved before sealing comes back as is; one this device cannot open is null. */
    fun unseal(stored: String): String? = stored

    /** Whether [stored] is a secret still kept as plain text on a platform that can seal it. */
    fun needsSealing(stored: String): Boolean = false
}
