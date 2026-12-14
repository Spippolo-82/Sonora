package io.ymusic.android

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import io.sonora.feature.connect.SonoraConnect
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger

/** Connect with the device model as its default name and a multicast lock while the network side runs. */
internal fun androidConnect(context: Context, settings: SettingsStore, log: Logger?): SonoraConnect {
    val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    val lock = wifi.createMulticastLock("sonora-connect").apply { setReferenceCounted(false) }
    return SonoraConnect(settings, log, Build.MODEL ?: "Android") { on -> if (on) lock.acquire() else if (lock.isHeld) lock.release() }
}
