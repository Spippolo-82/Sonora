package io.ymusic.android

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.annotation.DrawableRes
import io.sonora.core.spi.server.ServerKind
import io.ymusic.ui.auto.AutoTab

/** The tab's one-color icon, which the car tints; [server] is the active music server's kind. */
@DrawableRes
internal fun AutoTab.icon(server: ServerKind?): Int = when (this) {
    AutoTab.Home -> R.drawable.ic_auto_home
    AutoTab.Server -> when (server) {
        ServerKind.Navidrome -> R.drawable.ic_auto_navidrome
        ServerKind.Jellyfin -> R.drawable.ic_auto_jellyfin
        ServerKind.Plex -> R.drawable.ic_auto_plex
        ServerKind.WebDav -> R.drawable.ic_auto_folder
        ServerKind.Subsonic, null -> R.drawable.ic_auto_server
    }
    AutoTab.Podcasts -> R.drawable.ic_auto_podcasts
    AutoTab.YtMusic -> R.drawable.ic_auto_youtube_music
    AutoTab.YouTube -> R.drawable.ic_auto_youtube
    AutoTab.Device -> R.drawable.ic_auto_device
    AutoTab.Smart -> R.drawable.ic_auto_smart
}

/** The uri another app, such as Android Auto, reads the drawable by. */
internal fun Context.drawableUri(@DrawableRes id: Int): Uri = Uri.Builder()
    .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
    .authority(resources.getResourcePackageName(id))
    .appendPath(resources.getResourceTypeName(id))
    .appendPath(resources.getResourceEntryName(id))
    .build()
