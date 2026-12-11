package io.ymusic.android

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.WorkerThread
import io.ymusic.logstore.LogStore
import kmpcommon.log.Logger
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** Records a crash in the app log: a JVM one as it happens, and on the next start how the last process ended. */
internal object CrashCapture {

    fun installHandler(logger: () -> Logger, store: () -> LogStore) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                logger().fork("crash", mapOf("thread" to thread.name)).log(Logger.Level.ERROR, "the app crashed", error)
                runBlocking { withTimeoutOrNull(FLUSH_TIMEOUT_MS) { store().flush() } }
            } catch (_: Throwable) {
                // The process is dying: the system handler below must still run.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    @WorkerThread
    fun logPreviousExits(context: Context, logger: Logger) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        logExits(context, logger.fork("last-exit"))
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun logExits(context: Context, logger: Logger) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getLong(KEY_SEEN, 0L)
        val exits = context.getSystemService(ActivityManager::class.java)
            ?.getHistoricalProcessExitReasons(context.packageName, 0, MAX_EXITS)
            .orEmpty()
            .filter { it.timestamp > seen }
        if (exits.isEmpty()) return
        prefs.edit().putLong(KEY_SEEN, exits.maxOf { it.timestamp }).apply()
        // First run with this capture: only the newest exit, not the device's whole history.
        val shown = if (seen == 0L) exits.take(1) else exits
        for (exit in shown.sortedBy { it.timestamp }) {
            val level = if (exit.reason in FAILURES) Logger.Level.ERROR else Logger.Level.INFO
            logger.log(level, describe(exit))
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun describe(exit: ApplicationExitInfo): String = buildString {
        append("the previous process ended at ").append(java.time.Instant.ofEpochMilli(exit.timestamp))
        append(": ").append(reasonName(exit.reason))
        exit.description?.takeIf { it.isNotBlank() }?.let { append(" (").append(it).append(')') }
        append(" status=").append(exit.status)
        append(" importance=").append(exit.importance)
        append(" pss=").append(exit.pss / 1024).append("MB rss=").append(exit.rss / 1024).append("MB")
        if (exit.reason == ApplicationExitInfo.REASON_ANR) {
            exit.traceInputStream?.use { trace ->
                val head = trace.readNBytesCompat(TRACE_CAP).toString(Charsets.UTF_8)
                append('\n').append(head)
            }
        }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (out.size() < limit) {
            val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "dependency died"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "excessive resource usage"
        ApplicationExitInfo.REASON_EXIT_SELF -> "exited itself"
        ApplicationExitInfo.REASON_FREEZER -> "freezer"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "initialization failure"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
        ApplicationExitInfo.REASON_OTHER -> "other"
        ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE -> "package state change"
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> "package updated"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "permission change"
        ApplicationExitInfo.REASON_SIGNALED -> "signaled"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "user requested"
        ApplicationExitInfo.REASON_USER_STOPPED -> "user stopped"
        else -> "reason $reason"
    }

    private const val PREFS = "crash_capture"
    private const val KEY_SEEN = "last_exit_seen"
    private const val MAX_EXITS = 10
    private const val TRACE_CAP = 16 * 1024
    private const val FLUSH_TIMEOUT_MS = 1500L
    private val FAILURES = setOf(
        ApplicationExitInfo.REASON_ANR,
        ApplicationExitInfo.REASON_CRASH,
        ApplicationExitInfo.REASON_CRASH_NATIVE,
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
        ApplicationExitInfo.REASON_LOW_MEMORY,
    )
}
