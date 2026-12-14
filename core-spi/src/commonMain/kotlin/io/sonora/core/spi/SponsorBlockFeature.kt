package io.sonora.core.spi

import kotlinx.coroutines.flow.StateFlow

/** What SponsorBlock does with the playing video: it has no segments to skip (or SponsorBlock is off), skips them, or keeps them. */
enum class SponsorSkipState { Unavailable, Skipping, Kept }

/** Skipping the sponsor segments of YouTube videos, downloads of them included. */
interface SponsorBlockFeature : AppFeatureComponent {
    /** For the video that plays now. */
    val current: StateFlow<SponsorSkipState>

    /** Skips [videoId]'s segments again, or keeps them for that video alone. */
    suspend fun setSkipping(videoId: String, skip: Boolean)
}
