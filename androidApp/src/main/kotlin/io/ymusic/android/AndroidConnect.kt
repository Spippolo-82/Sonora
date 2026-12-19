package io.ymusic.android

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.net.wifi.WifiManager
import android.os.Build
import io.sonora.core.spi.DeviceKind
import io.sonora.feature.connect.SonoraConnect
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger

/** Connect with the device model as its default name and a multicast lock while the network side runs. */
internal fun androidConnect(context: Context, settings: SettingsStore, log: Logger?): SonoraConnect {
    val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    val lock = wifi.createMulticastLock("sonora-connect").apply { setReferenceCounted(false) }
    return SonoraConnect(settings, log, Build.MODEL ?: "Android", deviceKind(context)) { on ->
        if (on) lock.acquire() else if (lock.isHeld) lock.release()
    }
}

private const val TABLET_MIN_WIDTH_DP = 600

private fun deviceKind(context: Context): DeviceKind {
    val mode = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return when {
        mode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION -> DeviceKind.Tv
        context.resources.configuration.smallestScreenWidthDp >= TABLET_MIN_WIDTH_DP -> DeviceKind.Tablet
        else -> DeviceKind.Phone
    }
}
