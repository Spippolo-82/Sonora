package io.ymusic.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.ServerKind
import io.ymusic.ui.icons.BrandIcon
import io.ymusic.ui.icons.BrandIcons
import io.ymusic.ui.icons.Symbols

/** Which shape a source's badge takes, so its kind reads at a glance. */
internal enum class BadgeFamily { Server, Device, Service }

internal val ServerKind.brand: BrandIcon?
    get() = when (this) {
        ServerKind.Navidrome -> BrandIcons.Navidrome
        ServerKind.Jellyfin -> BrandIcons.Jellyfin
        ServerKind.Plex -> BrandIcons.Plex
        ServerKind.Subsonic, ServerKind.WebDav -> null
    }

/** The server kind's logo to tint like any icon. */
internal val ServerKind.icon: ImageVector get() = brand?.mono ?: if (this == ServerKind.WebDav) Symbols.Outlined.Folder else Symbols.Outlined.CloudQueue

/** A source or service where it is picked or managed: its logo in its own colors, on a tonal expressive shape. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SourceBadge(brand: BrandIcon?, fallback: ImageVector, family: BadgeFamily, size: Dp = 40.dp) {
    val polygon = when (family) {
        BadgeFamily.Server -> MaterialShapes.Cookie9Sided
        BadgeFamily.Device -> MaterialShapes.Cookie4Sided
        BadgeFamily.Service -> MaterialShapes.Clover4Leaf
    }
    Box(
        Modifier.size(size).clip(polygon.toShape()).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (brand != null) {
            Image(brand.color, null, Modifier.size(size * LOGO_SCALE))
        } else {
            Icon(fallback, null, Modifier.size(size * LOGO_SCALE), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

/** The badge of [source] as Fonti e account lists it; [server] is its account when it is a server. */
@Composable
internal fun DrawerSourceBadge(source: DrawerSource, server: io.sonora.core.spi.server.ServerAccount?, size: Dp = 40.dp) = when {
    server != null -> SourceBadge(server.kind.brand, server.kind.icon, BadgeFamily.Server, size)
    source.key == AppSource.YouTube.key -> SourceBadge(BrandIcons.YouTube, source.icon, BadgeFamily.Server, size)
    source.key == AppSource.YouTubeMusic.key -> SourceBadge(BrandIcons.YouTubeMusic, source.icon, BadgeFamily.Server, size)
    else -> SourceBadge(null, source.icon, BadgeFamily.Device, size)
}

private const val LOGO_SCALE = 0.5f
