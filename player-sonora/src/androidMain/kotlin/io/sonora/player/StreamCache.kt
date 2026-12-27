@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import io.sonora.core.spi.StreamCacheFeature
import kmpcommon.log.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import kotlin.concurrent.thread

/**
 * The server songs Sonora's engine keeps on disk. One per process: Media3 allows a single cache on a folder. It keeps
 * nothing until [identify] and [setLimit] are called.
 */
class StreamCache(context: Context, private val log: Logger?) : StreamCacheFeature, CacheDataSource.EventListener {
    private val appContext = context.applicationContext
    private val dir = File(appContext.cacheDir, "stream-cache")
    private val prefs = appContext.getSharedPreferences("stream-cache", Context.MODE_PRIVATE)
    private val evictor = StreamCacheEvictor(dir)

    @Volatile
    private var keyOf: (String) -> String? = { null }

    /** Reads its index from the disk the first time, so never touched on the main thread. */
    private val opened = lazy { SimpleCache(dir, evictor, StandaloneDatabaseProvider(appContext)) }

    override val savedBytes = MutableStateFlow(prefs.getLong(SAVED, 0L))

    internal val store: Cache get() = opened.value

    /** The name [uri]'s song is kept under, null when it is not to be kept. */
    internal fun keyOf(uri: Uri): String? = if (evictor.limit > 0L) keyOf(uri.toString()) else null

    override fun identify(keyOf: (address: String) -> String?) {
        this.keyOf = keyOf
    }

    override fun usedBytes(): Long = if (holdsNothing()) 0L else store.cacheSpace

    override fun setLimit(bytes: Long) {
        evictor.limit = bytes
        if (!holdsNothing()) evictor.trim(store)
    }

    override fun clear() {
        if (holdsNothing()) return
        store.keys.toList().forEach(store::removeResource)
    }

    /** What was kept of [uri]'s song could not be read as audio: the next time it comes from the server. */
    internal fun forget(uri: Uri) {
        val key = keyOf(uri) ?: return
        thread(name = "stream-cache-forget") {
            log?.log(Logger.Level.WARN, "a song that failed to play is dropped from the cache")
            store.removeResource(key)
        }
    }

    override fun onCachedBytesRead(cacheSizeBytes: Long, cachedBytesRead: Long) {
        savedBytes.update { it + cachedBytesRead }
        prefs.edit().putLong(SAVED, savedBytes.value).apply()
    }

    override fun onCacheIgnored(reason: Int) {
        log?.log(Logger.Level.WARN, "the cache failed and is left out for this song: reason=$reason")
    }

    private fun holdsNothing() = !opened.isInitialized() && !dir.exists()

    private companion object {
        const val SAVED = "savedBytes"
    }
}
