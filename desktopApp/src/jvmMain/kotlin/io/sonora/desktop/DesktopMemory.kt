package io.sonora.desktop

import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import io.ymusic.desktop.isLinux
import io.ymusic.desktop.isWindows
import io.ymusic.imageloader.ImageLoader
import kmpcommon.log.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps the desktop app's native footprint down. Most of what a JVM desktop app holds is outside the
 * heap: Skia pixels of decoded images, glibc's per-thread malloc arenas, freed native memory glibc
 * keeps mapped. None of it is bounded by `-Xmx`.
 */
internal object DesktopMemory {
    /** How long the window stays out of sight before its memory is let go: a quick minimize-restore keeps it. */
    private val HIDDEN_GRACE = 3.seconds

    /** Room for the Cleaner thread to release the Skia objects the collection found unreachable. */
    private val CLEANER_GRACE = 500.milliseconds

    /** glibc's `M_ARENA_MAX`. */
    private const val M_ARENA_MAX = -8

    /** The arenas `MALLOC_ARENA_MAX=2` would allow; set by hand because a jpackage launcher cannot set env. */
    private const val ARENA_LIMIT = 2

    /**
     * Caps glibc at [ARENA_LIMIT] malloc arenas, as `MALLOC_ARENA_MAX=2` does: glibc otherwise grows up
     * to 8 per core, each keeping its own freed memory. Before most threads exist, so first in `main`.
     * An explicit `MALLOC_ARENA_MAX` wins.
     */
    fun limitMallocArenas(log: Logger) {
        if (!isLinux || System.getenv("MALLOC_ARENA_MAX") != null) return
        try {
            val ok = libc().getFunction("mallopt").invokeInt(arrayOf(M_ARENA_MAX, ARENA_LIMIT))
            if (ok == 0) log.log(Logger.Level.WARN, "mallopt(M_ARENA_MAX) refused")
        } catch (e: Throwable) {
            log.log(Logger.Level.WARN, "mallopt unavailable (not glibc?)", e)
        }
    }

    /**
     * While the window is minimized or in the tray: after [HIDDEN_GRACE], drops the decoded-image
     * cache, collects so unreachable Skia bitmaps and the heap's free regions go back, then hands
     * freed native memory to the OS. Playback is not touched. Cancelled when the window returns.
     */
    suspend fun releaseWhileHidden(imageLoader: ImageLoader?, log: Logger) {
        delay(HIDDEN_GRACE)
        imageLoader?.trimMemoryCache(0f)
        withContext(Dispatchers.Default) {
            // The one explicit collection: G1 returns committed heap only on a full GC, and Skia's
            // native pixels are freed only once their Java wrapper is found unreachable.
            System.gc()
        }
        delay(CLEANER_GRACE)
        withContext(Dispatchers.IO) { returnFreedNativeMemory(log) }
    }

    private fun returnFreedNativeMemory(log: Logger) {
        try {
            when {
                isLinux -> libc().getFunction("malloc_trim").invokeInt(arrayOf(0L))
                isWindows -> {
                    val current = Pointer.createConstant(-1L)
                    val all = Pointer.createConstant(-1L)
                    val ok = NativeLibrary.getInstance("kernel32")
                        .getFunction("SetProcessWorkingSetSize", Function.ALT_CONVENTION)
                        .invokeInt(arrayOf(current, all, all))
                    if (ok == 0) log.log(Logger.Level.WARN, "SetProcessWorkingSetSize failed")
                }
            }
        } catch (e: Throwable) {
            log.log(Logger.Level.WARN, "native memory trim unavailable", e)
        }
    }

    private fun libc(): NativeLibrary = NativeLibrary.getInstance("c")
}
