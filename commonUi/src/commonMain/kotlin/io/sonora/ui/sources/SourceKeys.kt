package io.sonora.ui.sources

import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerSource
import io.ymusic.ui.AppSource
import io.ymusic.ui.serverSourceKey

/** The menu key ([io.ymusic.settings.AppSettings.activeSources]) of a registered source; null for a server account the app no longer has. */
internal fun menuKeyOf(source: MusicSourceExtension, servers: List<ServerAccount>): String? = menuKeyOf(source.sourceType, source.id, servers)

internal fun menuKeyOf(uri: MediaUri, servers: List<ServerAccount>): String? = menuKeyOf(uri.sourceType, uri.instanceId, servers)

private fun menuKeyOf(sourceType: String, instanceId: String, servers: List<ServerAccount>): String? = when (sourceType) {
    // What this source answers itself, search, Home feed and library, is YouTube Music's.
    YouTubeSource.SOURCE_TYPE -> AppSource.YouTubeMusic.key
    LocalSource.SOURCE_TYPE -> AppSource.Local.key
    ServerSource.SOURCE_TYPE -> serverAccountOf(instanceId, servers)?.let(::serverSourceKey)
    else -> otherSourceKey(sourceType, instanceId)
}

internal fun serverAccountOf(instanceId: String, servers: List<ServerAccount>): ServerAccount? =
    servers.firstOrNull { ServerSource.instanceId(it) == instanceId }

/** Whether the fan-outs may ask [source]: the menu has it and the user switched it on. */
internal fun ActiveSources.asks(source: MusicSourceExtension, servers: List<ServerAccount>): Boolean =
    menuKeyOf(source, servers)?.let(::isOn) == true
