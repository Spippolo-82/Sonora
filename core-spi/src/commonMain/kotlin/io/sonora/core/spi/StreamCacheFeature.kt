package io.sonora.core.spi

import kotlinx.coroutines.flow.StateFlow

/** The songs streamed from the servers, kept on disk as they play so that they start from there the next time. */
interface StreamCacheFeature : AppFeatureComponent {
    /** Every byte ever played from the disk rather than from a server. */
    val savedBytes: StateFlow<Long>

    /**
     * Sets how a song is recognized from its address: [keyOf] gives a name that holds for the same song at the same
     * quality and carries no credentials, or null for an address that is not to be kept. Called from any thread.
     */
    fun identify(keyOf: (address: String) -> String?)

    /** What the kept songs take on disk. Blocking. */
    fun usedBytes(): Long

    /** Drops the songs played longest ago beyond [bytes]; 0 empties the cache and keeps nothing. Blocking. */
    fun setLimit(bytes: Long)

    /** Blocking. */
    fun clear()
}
