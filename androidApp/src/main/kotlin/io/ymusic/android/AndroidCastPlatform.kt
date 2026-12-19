package io.ymusic.android

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.PowerManager
import io.sonora.feature.connect.cast.Chromecast
import io.ymusic.ui.cast.JvmCastPlatform
import io.ymusic.ui.cast.LocalMediaSource
import kmpcommon.log.Logger
import java.io.File
import java.io.FileInputStream

/**
 * Casting with Android's local files (content:// and file://), a multicast lock while scanning, and, while a session
 * is open, the CPU and Wi-Fi held awake and [CastForegroundService] in the foreground: the device fetches the music
 * from this one.
 */
internal fun androidCastPlatform(context: Context, log: Logger?): JvmCastPlatform {
    val resolver = context.contentResolver
    val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    val lock = wifi.createMulticastLock("sonora-cast").apply { setReferenceCounted(false) }
    val awake = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Sonora:cast").apply { setReferenceCounted(false) }
    val wifiAwake = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Sonora:cast").apply { setReferenceCounted(false) }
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
        onCasting = { device ->
            if (device != null) {
                awake.acquire()
                wifiAwake.acquire()
            } else {
                if (awake.isHeld) awake.release()
                if (wifiAwake.isHeld) wifiAwake.release()
            }
            CastForegroundService.casting(context.applicationContext, device?.name, log?.fork("cast"))
        },
    )
}
