package io.sonora.core.marks

import io.sonora.core.model.MediaUri
import io.ymusic.ui.playhistory.ScreenCache
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlin.time.Clock

/**
 * When each heart or rating was last taken away in its source: a list of that source read before then still has it.
 * Kept beside those saved lists, in [cache].
 */
class TakenMarks(private val cache: ScreenCache?, private val log: Logger?) {
    private val lock = Mutex()
    private var known: Map<String, Long>? = null

    suspend fun heartTaken(uri: MediaUri) = add(HEART + SourceMarks.keyOf(uri))

    suspend fun starsTaken(uri: MediaUri) = add(STARS + SourceMarks.keyOf(uri))

    /** What was taken away after a list read at [since], in epoch ms. */
    suspend fun after(since: Long): Taken = Taken(lock.withLock { load() }.filterValues { it >= since }.keys)

    /** The marks gone from a list since it was read. */
    class Taken(private val keys: Set<String>) {
        val none: Boolean get() = keys.isEmpty()

        fun heart(uri: MediaUri): Boolean = HEART + SourceMarks.keyOf(uri) in keys

        fun stars(uri: MediaUri): Boolean = STARS + SourceMarks.keyOf(uri) in keys
    }

    private suspend fun add(key: String) = lock.withLock {
        val now = Clock.System.now().toEpochMilliseconds()
        val next = (load() + (key to now)).entries.sortedByDescending { it.value }.take(MAX_KEPT).associate { it.key to it.value }
        known = next
        try {
            cache?.write(CACHE_KEY, Json.encodeToString(next))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "a mark taken away could not be saved; it is known until the app closes", e)
        }
    }

    private suspend fun load(): Map<String, Long> = known ?: try {
        cache?.read(CACHE_KEY)?.let { Json.decodeFromString<Map<String, Long>>(it) }.orEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "the marks taken away could not be read", e)
        emptyMap()
    }.also { known = it }

    private companion object {
        const val CACHE_KEY = "marks:taken"
        const val HEART = "h:"
        const val STARS = "s:"
        const val MAX_KEPT = 1_000
    }
}
