package io.sonora.core.spi

import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.MediaUri

/** How long a link the server makes stays valid; [days] null keeps the server's own default. */
enum class ShareExpiry(val days: Int?) {
    ServerDefault(null),
    Day(1),
    Week(7),
    Month(30),
    Year(365),
}

/** What a server-made link holds: [description] names it on the server, [downloadable] lets its visitors download. */
data class ShareLinkOptions(
    val expiry: ShareExpiry = ShareExpiry.ServerDefault,
    val description: String = "",
    val downloadable: Boolean = false,
)

/** How a source links to one of its entities. */
sealed interface ShareLinkOffer {
    /** A fixed public page (YouTube) or the item's page in the server's web client, which needs a login there. */
    data object Page : ShareLinkOffer

    /** A public link the server makes on request, with [ShareLinkOptions]; [downloadable] says whether visitors can be let download. */
    data class ServerMade(val downloadable: Boolean) : ShareLinkOffer
}

/** A source whose entities have links to share. */
interface ShareableCapability : SourceCapability {
    /** Null when this source has no link for [uri]. */
    fun shareOffer(uri: MediaUri): ShareLinkOffer?

    /** The link to [uri]; [options] apply to a [ShareLinkOffer.ServerMade] link only. */
    suspend fun shareLink(uri: MediaUri, options: ShareLinkOptions = ShareLinkOptions()): String
}

/** Sharing a track, album, artist or playlist: as a picture card, as lines of its lyrics, or as its link. */
interface ShareFeature : AppFeatureComponent {
    /** Whether this platform has a way to share [entity]: a picture card, or a link its source makes. */
    fun canShare(entity: CanonicalEntity): Boolean

    /** Opens the share sheet for [entity]. */
    fun share(entity: CanonicalEntity)
}
