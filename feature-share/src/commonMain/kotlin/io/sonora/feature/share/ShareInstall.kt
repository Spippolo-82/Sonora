package io.sonora.feature.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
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
import io.sonora.feature.share.resources.share_title
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger
import kotlinx.coroutines.flow.MutableStateFlow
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
    val prefs = ShareSettings(settings)
    val sheet = ShareSheetState(features, sources, prefs, platform, log?.fork(SHARE_FEATURE))
    features.install<ShareFeature>(sheet)
    ui.register(ShareTrackAction(sheet))
    ui.register(ShareOverlay(sheet))
    ui.register(ShareExtension(prefs, pictures = platform.shareImage != null))
}

/** The entity whose sheet is open, and what the sheet needs to share it. */
internal class ShareSheetState(
    val features: FeatureRegistry,
    val sources: SourceRegistry,
    val prefs: ShareSettings,
    val platform: SharePlatform,
    val log: Logger?,
) : ShareFeature {
    val open = MutableStateFlow<CanonicalEntity?>(null)

    /** Whether the sheet makes card pictures: the shell shares them and the user wants them. */
    val pictures: Boolean get() = platform.shareImage != null && prefs.cards.value

    fun linkOffer(entity: CanonicalEntity): ShareLinkOffer? = if (prefs.links.value) {
        sources.sourceFor(entity.uri)?.capability<ShareableCapability>()?.shareOffer(entity.uri)
    } else {
        null
    }

    suspend fun createLink(entity: CanonicalEntity, options: ShareLinkOptions): String {
        val capability = checkNotNull(sources.sourceFor(entity.uri)?.capability<ShareableCapability>()) { "the source has gone" }
        return capability.shareLink(entity.uri, options)
    }

    override fun canShare(entity: CanonicalEntity): Boolean =
        prefs.enabled.value && (pictures || linkOffer(entity) != null)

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

private class ShareOverlay(private val sheet: ShareSheetState) : OverlaySlot {
    override val id = SHARE_FEATURE
    override val ownerId = SHARE_FEATURE

    @Composable
    override fun Content() {
        val entity by sheet.open.collectAsState()
        entity?.let { ShareDialog(it, sheet) }
    }
}
