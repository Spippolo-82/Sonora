package io.sonora.feature.sponsorblock

import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.PlaybackControl
import io.sonora.core.spi.SkipRange
import io.sonora.core.spi.SponsorBlockFeature
import io.sonora.core.spi.SponsorSkipState
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.ui.sponsorblock.SponsorBlockSegment
import io.ymusic.ui.sponsorblock.SponsorBlockService
import io.ymusic.ui.sponsorblock.SponsorBlockSnapshot
import io.ymusic.ui.sponsorblock.SponsorBlockState
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Arms the player's skip ranges for the playing item from [service], keyed by its YouTube video id so
 * downloads of a video skip too, and keeps [current] for the Now Playing toggle. Reloads when the
 * enable setting or the per-video whitelist changes.
 */
internal class SkipSegmentsCoordinator(
    private val features: FeatureRegistry,
    private val service: SponsorBlockService,
    private val settings: SettingsStore,
    logger: Logger?,
) : SponsorBlockFeature {
    private val log = logger?.fork("sponsor-block")
    private val state = MutableStateFlow(SponsorSkipState.Unavailable)

    override val current: StateFlow<SponsorSkipState> = state.asStateFlow()

    override suspend fun setSkipping(videoId: String, skip: Boolean) {
        if (skip) service.removeFromWhitelist(videoId) else service.addToWhitelist(videoId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun run() {
        features.observe<PlaybackControl>().flatMapLatest { control ->
            if (control == null) return@flatMapLatest flowOf(null)
            combine(
                control.nowPlaying.map { it?.entry to it?.videoId }.distinctUntilChanged(),
                service.changes,
                settings.flow(AppSettings.sponsorBlockEnabled),
            ) { (entry, videoId), _, _ -> Triple(control, entry, videoId) }
        }.collectLatest { playing ->
            val (control, entry, videoId) = playing ?: return@collectLatest
            if (entry == null) {
                control.clearSkipRanges()
                state.value = SponsorSkipState.Unavailable
                return@collectLatest
            }
            val snapshot = try {
                videoId?.let { service.load(it) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "getSkipSegments failed", e)
                null
            }
            state.value = snapshot.skipState()
            if (control.nowPlaying.value?.entry == entry) {
                control.setSkipRanges(entry, snapshot?.segments.orEmpty().toSkipRanges())
            }
        }
    }
}

private fun SponsorBlockSnapshot?.skipState(): SponsorSkipState = when (this?.state) {
    SponsorBlockState.Available -> SponsorSkipState.Skipping
    SponsorBlockState.Whitelisted -> SponsorSkipState.Kept
    SponsorBlockState.Unavailable, null -> SponsorSkipState.Unavailable
}

private fun List<SponsorBlockSegment>.toSkipRanges(): List<SkipRange> = mapNotNull { seg ->
    val lengthMs = ((seg.endTime - seg.startTime) * 1_000.0).toLong()
    if (lengthMs < 1_000L) null else SkipRange(startMs = (seg.startTime * 1_000.0).toLong(), lengthMs = lengthMs)
}
