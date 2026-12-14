package io.ymusic.desktop

import io.sonora.feature.connect.cast.Chromecast
import io.ymusic.ui.cast.JvmCastPlatform
import io.ymusic.ui.cast.LocalMediaSource
import kmpcommon.log.Logger
import java.io.File
import java.io.FileInputStream
import java.net.URI

internal fun desktopCastPlatform(log: Logger?): JvmCastPlatform = JvmCastPlatform(
    opener = { uri ->
        val file = when {
            uri.startsWith("file:") -> File(URI(uri))
            uri.startsWith("/") || Regex("^[A-Za-z]:[\\\\/]").containsMatchIn(uri) -> File(uri)
            else -> null
        }
        file?.takeIf { it.isFile }?.let { f ->
            LocalMediaSource(f.length(), null) { offset -> FileInputStream(f).also { it.channel.position(offset) } }
        }
    },
    log = log,
    chromecast = Chromecast(log?.fork("cast")),
)

/** The computer's name, as Connect lists this device until the user renames it. */
internal fun desktopDeviceName(): String = (System.getenv("COMPUTERNAME") ?: System.getenv("HOSTNAME"))
    ?.takeIf { it.isNotBlank() }
    ?: runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() && it != "localhost" }
    ?: "Sonora desktop"
