package io.sonora.feature.sponsorblock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.FeatureExtension
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.design.NowPlayingActionSlot
import io.sonora.core.design.NowPlayingToggle
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.NowPlayingItem
import io.sonora.core.spi.PlaybackControl
import io.sonora.core.spi.SponsorBlockFeature
import io.sonora.core.spi.SponsorSkipState
import io.sonora.feature.sponsorblock.resources.Res
import io.sonora.feature.sponsorblock.resources.settings_sponsor_block
import io.sonora.feature.sponsorblock.resources.sponsor_block_excluded
import io.sonora.feature.sponsorblock.resources.sponsor_block_extension_hint
import io.sonora.feature.sponsorblock.resources.sponsor_block_included
import io.ymusic.remoteconfig.ApiService
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.sponsorblock.ServiceSponsorBlockApi
import io.ymusic.ui.sponsorblock.SponsorBlockService
import io.ymusic.ui.sponsorblock.SponsorBlockStore
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal const val SPONSOR_BLOCK_FEATURE = "sponsorblock"

/**
 * Installs SponsorBlock for the platform shell: the [SponsorBlockFeature] that arms the player's skip ranges
 * for what plays, and Now Playing's button that keeps or skips the playing video's segments. [api] is null
 * where the shell has no API service: then nothing is ever skipped.
 */
fun installSponsorBlock(
    features: FeatureRegistry,
    ui: UiExtensionRegistry,
    settings: SettingsStore,
    store: SponsorBlockStore,
    api: ApiService?,
    scope: CoroutineScope,
    log: Logger?,
) {
    val service = SponsorBlockService(api?.let(::ServiceSponsorBlockApi), store, settings, log)
    val coordinator = SkipSegmentsCoordinator(features, service, settings, log)
    features.install<SponsorBlockFeature>(coordinator)
    ui.register(SponsorBlockAction(features, coordinator))
    val enabled = settings.flow(AppSettings.sponsorBlockEnabled)
    ui.register(
        FeatureExtension(
            SPONSOR_BLOCK_FEATURE,
            Res.string.settings_sponsor_block,
            Res.string.sponsor_block_extension_hint,
            enabled,
            icon = SponsorBlockIcon,
            order = 50,
        ) { settings.put(AppSettings.sponsorBlockEnabled, it) },
    )
    ui.showWhile(SPONSOR_BLOCK_FEATURE, enabled, scope)
    scope.launch { coordinator.run() }
}

private class SponsorBlockAction(
    private val features: FeatureRegistry,
    private val feature: SponsorBlockFeature,
) : NowPlayingActionSlot {
    override val id = SPONSOR_BLOCK_FEATURE
    override val ownerId = SPONSOR_BLOCK_FEATURE
    override val icon: ImageVector get() = SponsorBlockIcon
    override val label: StringResource = Res.string.settings_sponsor_block

    override val toggle: @Composable () -> NowPlayingToggle? = toggle@{
        val state by feature.current.collectAsState()
        val playing by remember(features) {
            features.get<PlaybackControl>()?.nowPlaying ?: MutableStateFlow<NowPlayingItem?>(null)
        }.collectAsState()
        val scope = rememberCoroutineScope()
        val snackbar = LocalSonoraWidgets.current.rememberSnackbar()
        val included = stringResource(Res.string.sponsor_block_included)
        val excluded = stringResource(Res.string.sponsor_block_excluded)
        val videoId = playing?.videoId
        if (state == SponsorSkipState.Unavailable || videoId == null) return@toggle null
        val skipping = state == SponsorSkipState.Skipping
        NowPlayingToggle(on = skipping, description = if (skipping) included else excluded) {
            snackbar(if (skipping) excluded else included)
            scope.launch { feature.setSkipping(videoId, !skipping) }
        }
    }
}
