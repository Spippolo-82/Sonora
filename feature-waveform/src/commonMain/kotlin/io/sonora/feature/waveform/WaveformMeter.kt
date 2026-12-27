package io.sonora.feature.waveform

import io.sonora.core.spi.Waveform
import kmpcommon.uri.Uri
import kmpffmpeg.FfInputResolver
import kmpffmpeg.KmpProcessBuilder
import kmpffmpeg.autoClose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.BufferedSource
import okio.IOException
import okio.buffer
import okio.use
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.milliseconds

internal const val LEVELS = 256

/** Decodes a song with ffmpeg and measures it. */
internal class WaveformMeter(
    private val ffmpegBinary: String,
    private val inputResolver: FfInputResolver,
    private val environment: Map<String, String> = emptyMap(),
) {
    /** The profile, from the song at 8 kHz mono. */
    suspend fun measure(uri: Uri): Waveform {
        val windows = decode(uri, listOf("-ac", "1", "-ar", SAMPLE_RATE.toString()), ::windows)
        if (windows.isEmpty()) throw IOException("ffmpeg decoded no audio from $uri")
        return withContext(Dispatchers.Default) { waveformOf(windows) }
    }

    suspend fun loudness(uri: Uri): Loudness = decode(uri, listOf("-ar", LOUDNESS_RATE.toString()), ::loudnessOf)

    private suspend fun <T> decode(uri: Uri, format: List<String>, reduce: (BufferedSource) -> T): T = withContext(Dispatchers.Default) {
        inputResolver.resolve(uri).use { input ->
            KmpProcessBuilder(ffmpegBinary)
                .appendArg("-hide_banner", "-loglevel", "error", "-i", input.spec)
                .appendArg("-vn", "-sn", "-map_metadata", "-1")
                .appendArg(*format.toTypedArray())
                .appendArg("-c:a", "pcm_s16le", "-f", "wav", "pipe:1")
                .setEnv(environment)
                .discardStderr()
                .start()
                .autoClose { process ->
                    input.onProcessStarted(process)
                    // The fd read is not cancellable: it runs on the process's scope, which close() ends by killing the child.
                    val reading = process.scope.async(Dispatchers.IO) { process.stdout.buffer().use(reduce) }
                    try {
                        withTimeout(TIMEOUT_MS.milliseconds) { reading.await() }
                    } catch (e: TimeoutCancellationException) {
                        throw IOException("ffmpeg took over ${TIMEOUT_MS}ms to decode $uri", e)
                    }.also { process.exitCode.await() }
                }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 180_000L
    }
}

internal const val SAMPLE_RATE = 8000
private const val WINDOW_SAMPLES = 400
internal const val WINDOW_MS = WINDOW_SAMPLES * 1000L / SAMPLE_RATE

/** About -48 dBFS: below it a window counts as silence. */
private const val SILENCE = 0.004f

/** The RMS, 0..1, of each [WINDOW_MS] of the 16-bit mono WAV stream in [source]. */
internal fun windows(source: BufferedSource): FloatArray {
    skipToData(source)
    var out = FloatArray(4096)
    var count = 0
    var sum = 0.0
    var n = 0
    while (source.request(2)) {
        val s = source.readShortLe() / 32768.0
        sum += s * s
        if (++n == WINDOW_SAMPLES) {
            if (count == out.size) out = out.copyOf(count * 2)
            out[count++] = sqrt(sum / n).toFloat()
            sum = 0.0
            n = 0
        }
    }
    return out.copyOf(count)
}

private fun skipToData(source: BufferedSource) {
    if (!source.request(12)) return
    source.skip(12)
    while (source.request(8)) {
        val id = source.readUtf8(4)
        val size = source.readIntLe().toLong() and 0xFFFFFFFFL
        if (id == "data") return
        if (!source.request(size)) return
        source.skip(size)
    }
}

internal fun waveformOf(windows: FloatArray): Waveform {
    val first = windows.indexOfFirst { it >= SILENCE }
    val last = windows.indexOfLast { it >= SILENCE }
    val durationMs = windows.size * WINDOW_MS
    val levels = FloatArray(LEVELS)
    var peak = 0f
    for (i in 0 until LEVELS) {
        val from = i.toLong() * windows.size / LEVELS
        val to = max(from + 1, (i + 1).toLong() * windows.size / LEVELS).coerceAtMost(windows.size.toLong())
        var sum = 0f
        for (w in from.toInt() until to.toInt()) sum += windows[w]
        levels[i] = if (to > from) sum / (to - from) else 0f
        peak = max(peak, levels[i])
    }
    // The square root lifts the quiet parts, which a linear scale flattens to nothing.
    if (peak > 0f) for (i in levels.indices) levels[i] = sqrt(levels[i] / peak)
    return Waveform(
        levels = levels,
        durationMs = durationMs,
        leadSilenceMs = if (first < 0) 0L else first * WINDOW_MS,
        tailSilenceMs = if (last < 0) 0L else (windows.size - 1 - last) * WINDOW_MS,
    )
}
