package io.ymusic.desktop

import kmpcommon.log.Logger
import java.io.File

/**
 * Records crashes in the app log: a JVM exception as it happens; on the next start, a run that ended without
 * the JVM shutting down (a native crash, a kill) and the JVM's own crash report (`hs_err_pid*.log`) when it wrote one.
 */
internal object DesktopCrashCapture {

    fun installHandler(logger: Logger, flush: () -> Unit) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                logger.fork("crash", mapOf("thread" to thread.name)).log(Logger.Level.ERROR, "uncaught exception", error)
                flush()
            } catch (_: Throwable) {
                // Reporting must never stop the default handler below from running.
            }
            previous?.uncaughtException(thread, error) ?: error.printStackTrace()
        }
    }

    /** Logs how the previous run ended, then marks this one as running until the JVM shuts down. */
    fun checkPreviousRun(dataDir: File, logger: Logger) {
        val log = logger.fork("last-exit")
        val marker = File(dataDir, RUNNING_MARKER)
        val reports = crashReports()
        if (marker.exists()) {
            log.log(Logger.Level.ERROR, "the previous run ended without shutting down (since ${marker.readTextOrNull()?.trim()})")
        }
        for (report in reports) {
            log.log(Logger.Level.ERROR, "JVM crash report ${report.name}:\n" + summary(report))
            if (!report.delete()) log.log(Logger.Level.WARN, "the crash report ${report.name} could not be deleted")
        }
        try {
            marker.writeText(java.time.Instant.now().toString())
            Runtime.getRuntime().addShutdownHook(Thread { marker.delete() })
        } catch (e: java.io.IOException) {
            log.log(Logger.Level.WARN, "the running marker could not be written", e)
        }
    }

    /** This app's `hs_err_pid*.log` files where the JVM writes them: the working directory, else the temp directory. */
    private fun crashReports(): List<File> =
        listOfNotNull(System.getProperty("user.dir"), System.getProperty("java.io.tmpdir"), System.getProperty("user.home"))
            .map { File(it).absoluteFile }
            .distinct()
            .flatMap { dir -> dir.listFiles { file -> file.name.startsWith("hs_err_pid") && file.name.endsWith(".log") }.orEmpty().toList() }
            .filter { isOurs(it) }
            .sortedBy { it.lastModified() }

    /** Another Java program's report can sit in the same directory: only ours names our main class. */
    private fun isOurs(report: File): Boolean = report.useLines { lines ->
        lines.take(SCAN_LINES).any { it.startsWith("java_command:") && MAIN_CLASS in it }
    }

    /** The report's head (signal, problematic frame) and its native and Java frames, without the long memory dumps. */
    private fun summary(report: File): String = report.useLines { lines ->
        val kept = mutableListOf<String>()
        var inFrames = false
        for (line in lines.take(SCAN_LINES)) {
            when {
                line.startsWith("# ") || line.startsWith("Current thread") || line.startsWith("Stack:") -> kept += line
                line.startsWith("Native frames:") || line.startsWith("Java frames:") -> {
                    inFrames = true
                    kept += line
                }
                inFrames && line.isBlank() -> inFrames = false
                inFrames -> kept += line
            }
            if (kept.size >= SUMMARY_LINES) break
        }
        kept.joinToString("\n")
    }

    private fun File.readTextOrNull(): String? = try {
        readText()
    } catch (e: java.io.IOException) {
        null
    }

    private const val RUNNING_MARKER = "running.marker"
    private const val MAIN_CLASS = "io.ymusic.desktop"
    private const val SCAN_LINES = 4000
    private const val SUMMARY_LINES = 120
}
