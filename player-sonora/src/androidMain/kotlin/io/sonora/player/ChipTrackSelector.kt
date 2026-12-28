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
internal class ChipTrackSelector(context: Context, private val log: ((String) -> Unit)?) : TrackSelector() {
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
    private val decided = LinkedHashMap<Any, Processor?>()
    private val sounding = HashSet<Any>()

    /** Why songs go to the processor, or null while they go to the chip. */
    @Volatile
    private var processor: Processor? = Processor.SaverOff
        get() = field ?: Processor.Refused.takeIf { refused }

    /** The chip has turned a song down on the output in use, whatever the phone says it can do there. */
    @Volatile
    private var refused = false

    /**
     * Songs from the next one on go to the chip, or to the [processor] for that reason; the playing one too when
     * [now], at the cost of a short gap.
     */
    fun use(processor: Processor?, now: Boolean) {
        val changed = synchronized(decided) {
            val before = this.processor == null
            this.processor = processor
            val chip = this.processor == null
            val wrong = before != chip || (now && decided.values.any { (it == null) != chip })
            if (now && wrong) {
                decided.clear()
                sounding.clear()
            }
            wrong
        }
        if (changed) invalidate(null)
    }

    /** The chip did not take the song [periodId]: it is asked for no other one until [outputChanged]. */
    fun refusedByChip(periodId: MediaPeriodId?) {
        synchronized(decided) {
            refused = true
            periodId?.periodUid?.let { decided[it] = Processor.Refused }
        }
        invalidate(null)
    }

    /** The songs from the next one on may try the chip again. */
    fun outputChanged() {
        if (!refused) return
        refused = false
        invalidate(null)
    }

    /** The song [periodId] has started to fill the output, [decoded] by the processor or as it is for the chip. */
    fun reachedOutput(periodId: MediaPeriodId?, decoded: Boolean) {
        val song = periodId?.periodUid ?: return
        val why = synchronized(decided) {
            if (song !in decided || !sounding.add(song)) return
            decided.getValue(song)
        }
        if (decoded && why != Processor.SaverOff) log?.invoke("energy saver: this song stays on the processor, ${why?.reason ?: NOT_TAKEN}")
    }

    override fun selectTracks(
        rendererCapabilities: Array<RendererCapabilities>,
        trackGroups: TrackGroupArray,
        periodId: MediaPeriodId,
        timeline: Timeline,
    ): TrackSelectorResult {
        val result = tracks.selectTracks(rendererCapabilities, trackGroups, periodId, timeline)
        if (decide(periodId.periodUid) == null) return result
        val decoded = result.rendererConfigurations.map { config ->
            if (config == null || config.offloadModePreferred == AudioSink.OFFLOAD_MODE_DISABLED) config else RendererConfiguration.DEFAULT
        }
        return TrackSelectorResult(decoded.toTypedArray(), result.selections, result.tracks, result.info)
    }

    private fun decide(song: Any): Processor? = synchronized(decided) {
        if (song in sounding) return decided.getValue(song)
        decided.remove(song)
        decided[song] = processor
        if (decided.size > MAX_SONGS) {
            val oldest = decided.keys.first()
            decided -= oldest
            sounding -= oldest
        }
        processor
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

    enum class Processor(val reason: String) {
        SaverOff("the energy saver is off"),
        ScreenOn("it started with the screen on"),
        Speed("the speed is not 1x"),
        Refused("the audio chip refused this output"),
    }

    private companion object {
        const val NOT_TAKEN = "the audio chip does not take its format"

        /** The engine holds two songs at a time. */
        const val MAX_SONGS = 6
    }
}
