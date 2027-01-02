package io.sonora.ui.art

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.ymusic.imageloader.ImageLoader
import io.ymusic.ui.artImageRequest
import io.ymusic.ui.seedOf
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The seed color of each cover, by url, for the whole process: the theme, Now Playing's backdrop, the showcase, the
 * detail heads and the share cards ask for the same covers, and reopening a screen must not quantize them again.
 * A cover the network failed is waited for ([ImageLoader.loadRetrying]), so a caller must be cancelled with its cover.
 */
internal object ArtSeeds {
    private val lock = SynchronizedObject()
    private val seeds = LinkedHashMap<String, Color?>()

    /** Whether [url]'s seed is known; [cached] is then its seed, which may be null (a cover without one). */
    fun known(url: String): Boolean = synchronized(lock) { url in seeds }

    fun cached(url: String): Color? = synchronized(lock) { seeds[url] }

    /** [url]'s seed, worked out from the cover the first time; null for a cover without one or that did not load. */
    suspend fun of(loader: ImageLoader, url: String): Color? {
        if (known(url)) return cached(url)
        val bitmap = loader.loadRetryingOrNull(artImageRequest(url, SEED_PX, SEED_PX)) ?: return null
        val seed = withContext(Dispatchers.Default) { seedOf(seedPixels(bitmap)) }
        synchronized(lock) {
            seeds[url] = seed
            if (seeds.size > SEED_CACHE) seeds.remove(seeds.keys.first())
        }
        return seed
    }
}

/** The cover's pixels at most [SEED_PX] a side: the loader may hand back a larger decode it already holds. */
private fun seedPixels(bitmap: ImageBitmap): IntArray {
    if (maxOf(bitmap.width, bitmap.height) <= SEED_PX) return bitmap.toPixelMap().buffer
    val small = ImageBitmap(SEED_PX, SEED_PX)
    val paint = Paint().apply { filterQuality = FilterQuality.Low }
    Canvas(small).drawImageRect(bitmap, IntOffset.Zero, IntSize(bitmap.width, bitmap.height), IntOffset.Zero, IntSize(SEED_PX, SEED_PX), paint)
    return small.toPixelMap().buffer
}

private const val SEED_PX = 112
private const val SEED_CACHE = 128
