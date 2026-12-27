package io.sonora.feature.waveform

import io.sonora.core.model.TrackGain
import io.sonora.core.spi.SongGainFeature
import io.sonora.core.spi.SongGainRequest
import kmpcommon.WorkerThread
import kmpcommon.log.Logger
import kmpcommon.uri.Uri
import kmpffmpeg.metadata.FfmpegMetadataGetter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.IOException
import okio.Path

/** ReplayGain 2's reference level. */
private const val TARGET_LUFS = -18.0

/** A longer file (a mix, an audiobook) is not worth decoding whole; its tags still count. */
private const val MAX_MEASURED_MS = 20 * 60_000L

internal class SongGains(
    private val tags: FfmpegMetadataGetter,
    private val meter: WaveformMeter,
    private val store: SongGainStore,
    private val log: Logger?,
) : SongGainFeature {
    /** Held for a whole lookup, so one song is decoded at a time; also guards [known]. */
    private val looking = Mutex()

    /** A song without a gain is known as an empty one. */
    private val known = LinkedHashMap<String, TrackGain>()

    override suspend fun gain(request: SongGainRequest): TrackGain? = looking.withLock {
        val gain = known[request.key] ?: (kept(request.key) ?: found(request)).also { known[request.key] = it }
        if (known.size > MEMORY_ENTRIES) known.remove(known.keys.first())
        gain.takeIf { it != NONE }
    }

    private suspend fun kept(key: String): TrackGain? = try {
        withContext(Dispatchers.IO) { store.read(key) }
    } catch (e: IOException) {
        log?.log(Logger.Level.WARN, "a kept song gain could not be read; it is looked for again", e)
        null
    }

    /** A failure counts as no gain until the app restarts. */
    private suspend fun found(request: SongGainRequest): TrackGain = try {
        val uri = Uri.parse(request.uri)
        val gain = tags.getMetadata(uri).taggedGain() ?: measured(uri, request.durationMs)
        withContext(Dispatchers.IO) { store.write(request.key, gain) }
        gain
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "a song's gain could not be found; it plays at its own volume", e)
        NONE
    }

    private suspend fun measured(uri: Uri, durationMs: Long?): TrackGain {
        if (durationMs != null && durationMs > MAX_MEASURED_MS) return NONE
        val loudness = meter.loudness(uri)
        return TrackGain(trackDb = TARGET_LUFS - (loudness.lufs ?: return NONE), trackPeak = loudness.peak)
    }

    private companion object {
        const val MEMORY_ENTRIES = 256
        val NONE = TrackGain()
    }
}

/** One line per song under [dir], in a file named by its key's hash: track and album gain, track and album peak. */
internal class SongGainStore(private val fileSystem: FileSystem, private val dir: Path) {
    private fun file(key: String): Path = dir / (key.encodeUtf8().sha256().hex().take(32) + ".gain")

    @WorkerThread
    fun read(key: String): TrackGain? {
        val path = file(key)
        if (!fileSystem.exists(path)) return null
        val fields = fileSystem.read(path) { readUtf8() }.split(' ')
        if (fields.size != 4) return null
        val (track, album, trackPeak, albumPeak) = fields.map { it.toDoubleOrNull() }
        return TrackGain(track, album, trackPeak, albumPeak)
    }

    @WorkerThread
    fun write(key: String, gain: TrackGain) {
        fileSystem.createDirectories(dir)
        val path = file(key)
        val partial = dir / (path.name + ".part")
        fileSystem.write(partial) {
            writeUtf8(listOf(gain.trackDb, gain.albumDb, gain.trackPeak, gain.albumPeak).joinToString(" ") { it?.toString() ?: "-" })
        }
        fileSystem.atomicMove(partial, path)
    }
}
