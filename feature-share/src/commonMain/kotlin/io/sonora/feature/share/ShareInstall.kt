package io.sonora.feature.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.ExtensionSwitchSlot
import io.sonora.core.design.OverlaySlot
import io.sonora.core.design.TrackActionSlot
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.ShareFeature
import io.sonora.core.spi.ShareLinkOffer
import io.sonora.core.spi.ShareLinkOptions
import io.sonora.core.spi.ShareableCapability
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.capability
import io.sonora.feature.share.resources.Res
import io.sonora.feature.share.resources.share_switch_hint
import io.sonora.feature.share.resources.share_title
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import kmpcommon.log.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.StringResource

internal const val SHARE_FEATURE = "share"

/** What the shell hands the share sheet: its share sheets for text and pictures, null where it has none. */
class SharePlatform(
    val shareText: ((String) -> Unit)?,
    val shareImage: (suspend (ImageBitmap) -> Unit)?,
)

/**
 * Installs sharing for the platform shell: the [ShareFeature] the app's menus open, Share in the song
 * menus that features extend, and the sheet itself over the app.
 */
fun installShare(
    features: FeatureRegistry,
    sources: SourceRegistry,
    ui: UiExtensionRegistry,
    settings: SettingsStore,
    platform: SharePlatform,
    log: Logger?,
) {
    val sheet = ShareSheetState(features, sources, settings, platform, log?.fork(SHARE_FEATURE))
    features.install<ShareFeature>(sheet)
    ui.register(ShareTrackAction(sheet))
    ui.register(ShareOverlay(sheet))
    ui.register(ShareSwitch(settings))
}

/** The entity whose sheet is open, and what the sheet needs to share it. */
internal class ShareSheetState(
    val features: FeatureRegistry,
    val sources: SourceRegistry,
    private val settings: SettingsStore,
    val platform: SharePlatform,
    val log: Logger?,
) : ShareFeature {
    val open = MutableStateFlow<CanonicalEntity?>(null)

    fun linkOffer(entity: CanonicalEntity): ShareLinkOffer? =
        sources.sourceFor(entity.uri)?.capability<ShareableCapability>()?.shareOffer(entity.uri)

    suspend fun createLink(entity: CanonicalEntity, options: ShareLinkOptions): String {
        val capability = checkNotNull(sources.sourceFor(entity.uri)?.capability<ShareableCapability>()) { "the source has gone" }
        return capability.shareLink(entity.uri, options)
    }

    override fun canShare(entity: CanonicalEntity): Boolean =
        settings.flow(AppSettings.shareEnabled).value && (platform.shareImage != null || linkOffer(entity) != null)

    override fun share(entity: CanonicalEntity) {
        open.value = entity
    }

    fun close() {
        open.value = null
    }
}

private class ShareTrackAction(private val sheet: ShareSheetState) : TrackActionSlot {
    override val id = SHARE_FEATURE
    override val ownerId = SHARE_FEATURE
    override val order = 100
    override val icon: ImageVector get() = ShareIcon
    override val label: StringResource = Res.string.share_title

    override fun isAvailableFor(track: CanonicalTrack): Boolean = sheet.canShare(track)

    override suspend fun onAction(track: CanonicalTrack) = sheet.share(track)
}

private class ShareSwitch(private val settings: SettingsStore) : ExtensionSwitchSlot {
    override val id = SHARE_FEATURE
    override val ownerId = SHARE_FEATURE
    override val title: StringResource = Res.string.share_title
    override val summary: StringResource = Res.string.share_switch_hint
    override val icon: ImageVector get() = ShareIcon
    override val enabled: StateFlow<Boolean> = settings.flow(AppSettings.shareEnabled)

    override suspend fun setEnabled(enabled: Boolean) = settings.put(AppSettings.shareEnabled, enabled)
}

private class ShareOverlay(private val sheet: ShareSheetState) : OverlaySlot {
    override val id = SHARE_FEATURE
    override val ownerId = SHARE_FEATURE

    @Composable
    override fun Content() {
        val entity by sheet.open.collectAsState()
        entity?.let { ShareDialog(it, sheet) }
    }
}
