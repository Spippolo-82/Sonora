package io.sonora.feature.waveform

import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.SongGainFeature
import io.sonora.core.spi.Waveform
import io.sonora.core.spi.WaveformFeature
import io.sonora.core.spi.WaveformRequest
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kmpcommon.log.Logger
import kmpcommon.uri.Uri
import kmpffmpeg.FfInputResolver
import kmpffmpeg.metadata.FfmpegMetadataGetter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import projectcommon.net.HostCredentials
import projectcommon.net.NetworkMetering
import projectcommon.net.SharedHttp

/**
 * Installs the measured song profiles and the ReplayGain of songs on the device for a shell that ships ffmpeg at [ffmpegBinary]. [dir] keeps
 * them; [inputResolver] opens the device's own files.
 */
fun installWaveforms(
    features: FeatureRegistry,
    settings: SettingsStore,
    ffmpegBinary: String,
    inputResolver: FfInputResolver,
    fileSystem: FileSystem,
    dir: Path,
    log: Logger?,
) {
    val http = SharedHttp.client { interceptors += HostCredentials.interceptor }
    val meter = WaveformMeter(ffmpegBinary, inputResolver)
    features.install<WaveformFeature>(
        Waveforms(settings, meter, WaveformStore(fileSystem, dir), StreamCopy(http, fileSystem), log?.fork("waveform")),
    )
    features.install<SongGainFeature>(
        SongGains(FfmpegMetadataGetter(ffmpegBinary, inputResolver), meter, SongGainStore(fileSystem, dir / "gains"), log?.fork("song-gain")),
    )
}

internal class Waveforms(
    private val settings: SettingsStore,
    private val meter: WaveformMeter,
    private val store: WaveformStore,
    private val streams: StreamCopy,
    private val log: Logger?,
) : WaveformFeature {
    /** One measurement at a time: each is a decoder run, and a stream's is a download too. */
    private val measuring = Mutex()
    private val memory = Mutex()
    private val known = LinkedHashMap<String, Waveform>()
    private val failed = HashSet<String>()
    private var scratchCleared = false

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun waveform(request: WaveformRequest): Flow<Waveform?> {
        if (!request.streamed) return profile(request, measure = true)
        val streamed = settings.flow(AppSettings.waveformStreamed)
        val wifiOnly = settings.flow(AppSettings.waveformWifiOnly)
        return combine(streamed, wifiOnly) { on, wifi -> on && !(wifi && NetworkMetering.metered()) }
            .distinctUntilChanged()
            .flatMapLatest { profile(request, measure = it) }
    }

    private fun profile(request: WaveformRequest, measure: Boolean): Flow<Waveform?> = flow {
        val kept = kept(request.key)
        if (kept != null || !measure) {
            emit(kept)
            return@flow
        }
        emit(null)
        measured(request)?.let { emit(it) }
    }

    private suspend fun kept(key: String): Waveform? {
        memory.withLock { known[key] }?.let { return it }
        val stored = try {
            withContext(Dispatchers.IO) { store.read(key) }
        } catch (e: okio.IOException) {
            log?.log(Logger.Level.WARN, "a kept song profile could not be read; it is measured again", e)
            null
        }
        return stored?.also { remember(key, it) }
    }

    private suspend fun remember(key: String, waveform: Waveform) = memory.withLock {
        known[key] = waveform
        if (known.size > MEMORY_ENTRIES) known.remove(known.keys.first())
    }

    private suspend fun measured(request: WaveformRequest): Waveform? = measuring.withLock {
        kept(request.key)?.let { return it }
        if (memory.withLock { request.key in failed }) return null
        try {
            val waveform = if (request.streamed) measureStream(request) else meter.measure(Uri.parse(request.uri))
            withContext(Dispatchers.IO) { store.write(request.key, waveform) }
            remember(request.key, waveform)
            waveform
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.fork("measure", mapOf("streamed" to request.streamed))?.log(Logger.Level.WARN, "a song profile could not be measured; its bar keeps the drawn heights", e)
            memory.withLock { failed += request.key }
            null
        }
    }

    private suspend fun measureStream(request: WaveformRequest): Waveform {
        if (!scratchCleared) {
            withContext(Dispatchers.IO) { store.clearScratch() }
            scratchCleared = true
        }
        val copy = store.scratch(request.key)
        try {
            streams.fetch(request.uri, copy)
            return meter.measure(Uri.parse("file:$copy"))
        } finally {
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { streams.discard(copy) }
        }
    }

    private companion object {
        const val MEMORY_ENTRIES = 48
    }
}

internal val WaveformRequest.streamed: Boolean get() = uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)
