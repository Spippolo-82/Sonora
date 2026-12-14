package io.ymusic.android

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import io.sonora.feature.connect.cast.Chromecast
import io.ymusic.ui.cast.JvmCastPlatform
import io.ymusic.ui.cast.LocalMediaSource
import kmpcommon.log.Logger
import java.io.File
import java.io.FileInputStream

/** Casting with Android's local files (content:// and file://) and a multicast lock while scanning. */
internal fun androidCastPlatform(context: Context, log: Logger?): JvmCastPlatform {
    val resolver = context.contentResolver
    val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    val lock = wifi.createMulticastLock("sonora-cast").apply { setReferenceCounted(false) }
    return JvmCastPlatform(
        opener = { uri ->
            when {
                uri.startsWith("content://") -> {
                    val parsed = Uri.parse(uri)
                    val length = resolver.openAssetFileDescriptor(parsed, "r")?.use { it.length }?.takeIf { it >= 0 }
                    length?.let { size ->
                        LocalMediaSource(size, resolver.getType(parsed)) { offset ->
                            val fd = resolver.openAssetFileDescriptor(parsed, "r") ?: error("$uri can no longer be opened")
                            fd.createInputStream().also { stream ->
                                (stream as? FileInputStream)?.channel?.position(fd.startOffset + offset) ?: stream.skip(offset)
                            }
                        }
                    }
                }
                uri.startsWith("file://") || uri.startsWith("/") -> {
                    val file = File(if (uri.startsWith("/")) uri else Uri.parse(uri).path.orEmpty())
                    file.takeIf { it.isFile }?.let { f ->
                        LocalMediaSource(f.length(), null) { offset -> FileInputStream(f).also { it.channel.position(offset) } }
                    }
                }
                else -> null
            }
        },
        log = log,
        chromecast = Chromecast(log?.fork("cast")),
        onScanning = { scanning -> if (scanning) lock.acquire() else if (lock.isHeld) lock.release() },
    )
}
