package io.ymusic.ui.server

import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kotlin.concurrent.Volatile

/** Whether the device is on a metered network (mobile data). A shell that can tell sets [metered]. */
object NetworkMetering {
    @Volatile
    var metered: () -> Boolean = { false }
}

/** The bitrate in kbps server streams ask for on the current network; 0 = the original file. */
internal fun streamKbps(settings: SettingsStore): Int =
    settings.flow(if (NetworkMetering.metered()) AppSettings.streamKbpsMobile else AppSettings.streamKbps).value

/** The Subsonic `stream` parameters for [kbps]: none for the original, else MP3 at that bitrate. */
internal fun subsonicQuality(kbps: Int): Map<String, String> =
    if (kbps <= 0) emptyMap() else mapOf("format" to "mp3", "maxBitRate" to "$kbps", "estimateContentLength" to "true")
