package io.sonora.feature.connect.cast

import io.sonora.core.spi.cast.CastDevice
import io.sonora.core.spi.cast.CastSession
import io.sonora.core.spi.cast.ChromecastProtocol
import kmpcommon.WorkerThread
import kmpcommon.log.Logger

/** Chromecast for the JVM shells: discovery by mDNS and CASTV2 sessions to Google's receivers. */
class Chromecast(private val log: Logger?) : ChromecastProtocol {
    @WorkerThread
    override fun scan(timeoutMs: Int): List<CastDevice> = CastMdns.scan(timeoutMs)

    override suspend fun connect(device: CastDevice): CastSession = ChromecastSession.connect(device, log)
}
