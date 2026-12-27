package io.sonora.core.playback

import io.sonora.core.spi.StreamCacheFeature
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tells the cache of streamed songs which addresses are a server's songs, and the size the user chose. */
internal fun AppGraph.bindStreamCache(scope: CoroutineScope) {
    scope.launch {
        core.features.observe<StreamCacheFeature>().filterNotNull().collectLatest { cache ->
            cache.identify { address -> tracks.trackAt(address)?.let { "$it${qualityIn(address)}" } }
            settings.flow(AppSettings.streamCacheMaxMb).collect { mb ->
                try {
                    withContext(Dispatchers.IO) { cache.setLimit(mb * 1024L * 1024L) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger?.fork("stream-cache")?.log(Logger.Level.WARN, "setting the cache's limit failed", e)
                }
            }
        }
    }
}

/** The parts of a stream's address that ask for another version of the same song; everything else may be a credential. */
private val QUALITY_PARAMETERS = setOf("format", "maxBitRate", "Container", "AudioCodec", "MaxStreamingBitrate")

private fun qualityIn(address: String): String =
    address.substringAfter('?', "").split('&').filter { it.substringBefore('=') in QUALITY_PARAMETERS }.sorted().joinToString("") { "|$it" }
