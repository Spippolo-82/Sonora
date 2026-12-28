@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.trackselection.TrackSelector
import androidx.media3.exoplayer.trackselection.TrackSelectorResult
import androidx.media3.exoplayer.upstream.BandwidthMeter

/**
 * Decides song by song who decodes: the phone's audio chip (offload) or the processor. ExoPlayer's own switch covers
 * the playing song too and would interrupt it, so a song that has reached the output keeps its decoder here.
 */
internal class ChipTrackSelector(context: Context) : TrackSelector() {
    private val tracks = DefaultTrackSelector(context).apply {
        parameters = buildUponParameters()
            .setAudioOffloadPreferences(
                AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                    .setIsGaplessSupportRequired(true)
                    .build(),
            )
            .build()
    }

    /** By song, latest last; guarded by itself, as the output and the player ask from different threads. */
    private val decided = LinkedHashMap<Any, Boolean>()
    private val sounding = HashSet<Any>()

    @Volatile
    private var chip = false

    /** Songs from the next one on go to the chip or not; the playing one too when [now], at the cost of a short gap. */
    fun use(chip: Boolean, now: Boolean) {
        val changed = synchronized(decided) {
            val wrong = this.chip != chip || (now && decided.values.any { it != chip })
            this.chip = chip
            if (now && wrong) {
                decided.clear()
                sounding.clear()
            }
            wrong
        }
        if (changed) invalidate(null)
    }

    /** The song [periodId] has started to fill the output. */
    fun reachedOutput(periodId: MediaPeriodId?) {
        val song = periodId?.periodUid ?: return
        synchronized(decided) { if (song in decided) sounding += song }
    }

    override fun selectTracks(
        rendererCapabilities: Array<RendererCapabilities>,
        trackGroups: TrackGroupArray,
        periodId: MediaPeriodId,
        timeline: Timeline,
    ): TrackSelectorResult {
        val result = tracks.selectTracks(rendererCapabilities, trackGroups, periodId, timeline)
        if (decide(periodId.periodUid)) return result
        val processor = result.rendererConfigurations.map { config ->
            if (config == null || config.offloadModePreferred == AudioSink.OFFLOAD_MODE_DISABLED) config else RendererConfiguration.DEFAULT
        }
        return TrackSelectorResult(processor.toTypedArray(), result.selections, result.tracks, result.info)
    }

    private fun decide(song: Any): Boolean = synchronized(decided) {
        if (song in sounding) return decided.getValue(song)
        decided.remove(song)
        decided[song] = chip
        if (decided.size > MAX_SONGS) {
            val oldest = decided.keys.first()
            decided -= oldest
            sounding -= oldest
        }
        chip
    }

    override fun init(listener: InvalidationListener, bandwidthMeter: BandwidthMeter) {
        super.init(listener, bandwidthMeter)
        tracks.init(listener, bandwidthMeter)
    }

    override fun release() {
        super.release()
        tracks.release()
    }

    override fun onSelectionActivated(info: Any?) = tracks.onSelectionActivated(info)

    override fun onParametersActivated(parameters: TrackSelectionParameters?) = tracks.onParametersActivated(parameters)

    override fun getParameters(): TrackSelectionParameters = tracks.parameters

    override fun setParameters(parameters: TrackSelectionParameters) = tracks.setParameters(parameters)

    override fun isSetParametersSupported(): Boolean = tracks.isSetParametersSupported

    override fun setAudioAttributes(audioAttributes: AudioAttributes) = tracks.setAudioAttributes(audioAttributes)

    override fun getRendererCapabilitiesListener(): RendererCapabilities.Listener? = tracks.rendererCapabilitiesListener

    private companion object {
        /** The engine holds two songs at a time. */
        const val MAX_SONGS = 6
    }
}
