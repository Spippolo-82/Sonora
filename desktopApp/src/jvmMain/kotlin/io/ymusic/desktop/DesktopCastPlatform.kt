package io.ymusic.desktop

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
)
