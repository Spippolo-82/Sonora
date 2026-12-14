package io.ymusic.desktop

import io.sonora.source.server.HomeNetwork
import kmpcommon.log.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** The Wi-Fi network's name for [HomeNetwork] on Linux (NetworkManager, else wireless-tools) and Windows (netsh). */
internal object DesktopWifi {
    @Volatile
    private var current: String? = null

    fun bind(logger: Logger) {
        if (!isLinux && !isWindows) return
        val log = logger.fork("wifi")
        HomeNetwork.namesWifi = true
        HomeNetwork.wifiName = { current }
        HomeNetwork.requestAccess = {
            withContext(Dispatchers.IO) { refresh(log) }
            true
        }
        Thread({
            while (true) {
                refresh(log)
                Thread.sleep(POLL_MS)
            }
        }, "wifi-name").apply { isDaemon = true }.start()
    }

    private fun refresh(log: Logger) {
        val name = read(log)
        if (name != current) {
            current = name
            HomeNetwork.changes.value++
        }
    }

    private fun read(log: Logger): String? = if (isWindows) {
        run(log, "netsh", "wlan", "show", "interfaces")?.lineSequence()
            ?.map { it.trim() }
            ?.firstOrNull { it.startsWith("SSID") && ':' in it }
            ?.substringAfter(':')?.trim()
    } else {
        run(log, "nmcli", "-t", "-f", "ACTIVE,SSID", "dev", "wifi")?.lineSequence()
            ?.firstOrNull { it.startsWith("yes:") }
            ?.removePrefix("yes:")?.replace("\\:", ":")
            ?: run(log, "iwgetid", "-r")?.trim()
    }?.takeIf { it.isNotEmpty() }

    /** [command]'s output, or null when it is missing, fails or hangs: then the name is simply unknown. */
    private fun run(log: Logger, vararg command: String): String? = try {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        if (!process.waitFor(TIMEOUT_S, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            null
        } else {
            process.inputStream.bufferedReader().readText().takeIf { process.exitValue() == 0 }
        }
    } catch (e: java.io.IOException) {
        if (missing.add(command[0])) log.log(Logger.Level.INFO, "${command[0]} is not available to read the Wi-Fi name", e)
        null
    }

    private val missing = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private const val POLL_MS = 15_000L
    private const val TIMEOUT_S = 3L
}
