@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import java.io.File
import java.util.TreeSet

/**
 * Drops what was played longest ago, as Media3's own evictor does, with a limit that can change while the app runs
 * and that leaves the last of the disk free. The cache calls it under its own lock.
 */
internal class StreamCacheEvictor(private val dir: File) : CacheEvictor {
    private val byAge = TreeSet<CacheSpan> { a, b ->
        compareValues(a.lastTouchTimestamp, b.lastTouchTimestamp).takeIf { it != 0 } ?: a.compareTo(b)
    }
    private var size = 0L

    @Volatile
    var limit = 0L

    fun trim(cache: Cache) = synchronized(cache) { makeRoom(cache, 0L) }

    override fun requiresCacheSpanTouches() = true

    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != C.LENGTH_UNSET.toLong()) makeRoom(cache, length)
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        byAge.add(span)
        size += span.length
        makeRoom(cache, 0L)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        byAge.remove(span)
        size -= span.length
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    private fun makeRoom(cache: Cache, needed: Long) {
        val room = minOf(limit, size + dir.usableSpace - KEPT_FREE_BYTES)
        while (size + needed > room && byAge.isNotEmpty()) cache.removeSpan(byAge.first())
    }

    private companion object {
        const val KEPT_FREE_BYTES = 100L * 1024 * 1024
    }
}
