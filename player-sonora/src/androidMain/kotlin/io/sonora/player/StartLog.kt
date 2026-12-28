@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player

import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import kmpcommon.log.Logger
import projectcommon.net.NetworkMetering
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Writes to the log how long a stream took to start and where the time went, when it ran dry, and how long the sound
 * paused between two songs. A stream's address carries the account's token, so no line names it.
 */
internal class StartLog(private val log: Logger) : TransferListener {
    private class Requests {
        val opened = AtomicInteger()
        val answered = AtomicInteger()
        val bytes = AtomicLong()
        val failures = AtomicInteger()

        @Volatile var openedAt = 0L

        @Volatile var firstAnswerMs = -1L

        @Volatile var status = 0
    }

    /** By stream address, filled on the loader's threads; a song fetched ahead has its requests here before it starts. */
    private val requests = ConcurrentHashMap<Uri, Requests>()

    private var starting: Uri? = null
    private var startedAt = 0L
    private var dryAt = 0L
    private var soughtAt = 0L
    private var endedAt = 0L

    fun watch(player: ExoPlayer) {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) = stateChanged(player, playbackState)

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying || endedAt == 0L) return
                val pause = since(endedAt)
                if (pause < MAX_PAUSE_MS) log.log(Logger.Level.INFO, "next song after a pause of ${pause}ms")
                endedAt = 0L
            }

            override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) soughtAt = now()
            }
        })
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioTrackInitialized(eventTime: AnalyticsListener.EventTime, config: AudioSink.AudioTrackConfig) {
                val samples = if (config.offload) "audio chip, encoding ${config.encoding}" else if (config.encoding == C.ENCODING_PCM_FLOAT) "float" else "encoding ${config.encoding}"
                sound("output opened: $samples ${config.sampleRate}Hz")
            }

            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long,
            ) = log.log(Logger.Level.WARN, "the output ran out of sound: buffer=${bufferSizeMs}ms last fed ${elapsedSinceLastFeedMs}ms ago")

            override fun onLoadError(
                eventTime: AnalyticsListener.EventTime,
                loadEventInfo: LoadEventInfo,
                mediaLoadData: MediaLoadData,
                error: IOException,
                wasCanceled: Boolean,
            ) {
                val first = of(loadEventInfo.dataSpec.uri).failures.getAndIncrement() == 0
                if (first && !wasCanceled) log.log(Logger.Level.WARN, "a song's data failed to load; it is tried again", error)
            }
        })
    }

    /** What the songs' sound goes through; called on the playback thread too. */
    fun sound(line: String, failure: Throwable? = null) =
        log.log(if (failure == null) Logger.Level.INFO else Logger.Level.WARN, line, failure)

    /** The engine was given [uri] to play; [ready] when it already held it. */
    fun loading(uri: Uri, ready: Boolean) {
        gaveUp()
        dryAt = 0L
        if (ready || !uri.isStream()) return
        requests.remove(uri)
        starting = uri
        startedAt = now()
    }

    /** The playing song came to its end and the next one is about to be loaded. */
    fun ended() {
        endedAt = now()
    }

    /** The next song was held ready and is already playing. */
    fun wentOn() {
        if (endedAt != 0L) log.log(Logger.Level.INFO, "next song without stopping the sound")
        endedAt = 0L
    }

    /** A crossfade covers the change: the output is reopened for the next song under the outgoing one's tail. */
    fun crossfaded(ms: Long) {
        log.log(Logger.Level.INFO, "next song with a crossfade of ${ms}ms")
        endedAt = 0L
    }

    /** The user paused: there is no pause of the engine's to time. */
    fun interrupted() {
        endedAt = 0L
    }

    fun stopped() {
        gaveUp()
        endedAt = 0L
        dryAt = 0L
    }

    private fun gaveUp() {
        val uri = starting ?: return
        starting = null
        log.log(Logger.Level.WARN, "stream left after ${since(startedAt)}ms without starting: ${describe(uri)}")
    }

    private fun stateChanged(player: ExoPlayer, state: Int) {
        when (state) {
            Player.STATE_READY -> {
                val uri = starting
                if (uri != null) {
                    starting = null
                    val format = player.audioFormat
                    log.log(
                        Logger.Level.INFO,
                        "stream ready in ${since(startedAt)}ms: ${describe(uri)} format=${format?.sampleMimeType} " +
                            "rate=${format?.sampleRate} buffered=${player.totalBufferedDuration}ms",
                    )
                } else if (dryAt != 0L) {
                    log.log(Logger.Level.WARN, "stream ran dry for ${since(dryAt)}ms")
                }
                dryAt = 0L
            }
            Player.STATE_ENDED -> {
                log.log(Logger.Level.INFO, "the song ended with no next one held ready")
                endedAt = now()
            }
            Player.STATE_BUFFERING -> {
                val ownSeek = soughtAt != 0L && since(soughtAt) < SEEK_MS
                val streams = player.currentMediaItem?.localConfiguration?.uri?.isStream() == true
                if (starting == null && streams && player.playWhenReady && !ownSeek) dryAt = now()
            }
        }
    }

    private fun describe(uri: Uri): String {
        val r = requests[uri] ?: return "no request sent metered=${NetworkMetering.metered()}"
        val answer = if (r.firstAnswerMs >= 0) "${r.firstAnswerMs}ms status=${r.status}" else "none"
        return "answer=$answer requests=${r.opened.get()} answered=${r.answered.get()} failures=${r.failures.get()} " +
            "read=${r.bytes.get() / 1024}kB metered=${NetworkMetering.metered()}"
    }

    private fun of(uri: Uri): Requests {
        if (requests.size > MAX_STREAMS) requests.keys.removeAll { it != starting && it != uri }
        return requests.getOrPut(uri) { Requests() }
    }

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        of(dataSpec.uri).run {
            opened.incrementAndGet()
            openedAt = now()
        }
    }

    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        of(dataSpec.uri).run {
            if (answered.getAndIncrement() == 0) {
                firstAnswerMs = since(openedAt)
                status = (source as? HttpDataSource)?.responseCode ?: 0
            }
        }
    }

    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (bytesTransferred != C.RESULT_END_OF_INPUT) of(dataSpec.uri).bytes.addAndGet(bytesTransferred.toLong())
    }

    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit

    private fun Uri.isStream() = scheme?.startsWith("http", ignoreCase = true) == true

    private fun now() = SystemClock.elapsedRealtime()

    private fun since(at: Long) = now() - at

    private companion object {
        const val MAX_STREAMS = 8

        /** Buffering this soon after a seek is the seek's. */
        const val SEEK_MS = 500L

        /** A longer one is a queue that had stopped, not a change of song. */
        const val MAX_PAUSE_MS = 60_000L
    }
}
