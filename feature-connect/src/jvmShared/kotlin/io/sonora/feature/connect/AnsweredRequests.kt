package io.sonora.feature.connect

import io.sonora.feature.connect.ConnectWire.MAX_CLOCK_SKEW_MS

/** The requests answered within the clock skew a request may carry, so a recorded one is not answered twice. */
internal class AnsweredRequests {
    private val seen = LinkedHashMap<String, Long>()

    /** False when [nonce] was already answered. */
    @Synchronized
    fun firstTime(nonce: String, now: Long): Boolean {
        val oldest = now - 2 * MAX_CLOCK_SKEW_MS
        val entries = seen.entries.iterator()
        while (entries.hasNext()) {
            if (entries.next().value >= oldest && seen.size <= MAX_KEPT) break
            entries.remove()
        }
        return seen.putIfAbsent(nonce, now) == null
    }

    private companion object {
        const val MAX_KEPT = 4096
    }
}
