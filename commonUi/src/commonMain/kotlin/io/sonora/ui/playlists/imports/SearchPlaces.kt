package io.sonora.ui.playlists.imports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.SearchableCapability
import io.sonora.core.spi.StreamableCapability
import io.sonora.core.spi.has
import io.sonora.core.spi.server.ServerAccount
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.sources.isOtherSourceKey
import io.sonora.ui.sources.otherSourceKey
import io.sonora.ui.sources.sourceIcon
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.errorMessage
import io.ymusic.ui.icon
import io.ymusic.ui.otherSources
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.search_source_failed
import io.ymusic.ui.serverSourceKey
import io.ymusic.ui.sourceTitle
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** A source an imported playlist's songs can be looked for in, by its key in the sources menu. */
internal data class SearchPlace(val key: String, val on: Boolean)

/** The places in the user's order, or at first the servers, the sources with no pages of their own, the device, then YouTube Music, on as their source is. */
internal fun searchPlaces(graph: AppGraph): List<SearchPlace> {
    val servers = graph.servers.accounts().map(::serverSourceKey)
    val others = graph.core.sources.otherSources().filter { it.has<SearchableCapability>() && it.has<StreamableCapability>() }.map(::placeKey)
    val offered = servers + others + listOfNotNull(AppSource.Local.key.takeIf { graph.mediaStore != null }) + AppSource.YouTubeMusic.key
    val active = ActiveSources.of(graph.settings.flow(AppSettings.activeSources).value, offered + AppSource.YouTube.key)
    val saved = graph.settings.flow(AppSettings.importPlaces).value.lineSequence()
        .mapNotNull { line -> line.substringBeforeLast('=', "").takeIf { it in offered }?.let { SearchPlace(it, line.endsWith("=1")) } }.toList()
    val rest = offered.filter { key -> saved.none { it.key == key } }
    return saved + rest.map { key -> SearchPlace(key, active.isOn(key)) }
}

private fun placeKey(source: MusicSourceExtension): String = otherSourceKey(source.sourceType, source.id)

/** The source [place] names, when it is one with no pages of its own. */
internal fun otherSourceAt(graph: AppGraph, place: String): MusicSourceExtension? =
    if (isOtherSourceKey(place)) graph.core.sources.otherSources().firstOrNull { placeKey(it) == place } else null

internal suspend fun saveSearchPlaces(graph: AppGraph, places: List<SearchPlace>) =
    graph.settings.put(AppSettings.importPlaces, places.joinToString("\n") { "${it.key}=${if (it.on) 1 else 0}" })

@Composable
internal fun placeLabel(graph: AppGraph, key: String): String {
    val servers = rememberServers(graph)
    otherSourceAt(graph, key)?.let { return it.displayName }
    return sourceTitle(AppSource.of(key) ?: AppSource.Server, servers.firstOrNull { serverSourceKey(it) == key }, servers)
}

/** That [place] did not answer, and why. */
@Composable
internal fun failureLine(graph: AppGraph, place: String, error: Throwable): String =
    stringResource(Res.string.search_source_failed, placeLabel(graph, place)) + " · " + errorMessage(error.errorCode() ?: "E60084")

@Composable
internal fun placeIcon(graph: AppGraph, key: String): ImageVector =
    AppSource.of(key)?.icon ?: otherSourceAt(graph, key)?.let { graph.core.uiExtensions.sourceIcon(it.sourceType) } ?: rememberServers(graph).firstOrNull { serverSourceKey(it) == key }?.kind?.icon ?: AppSource.Server.icon

@Composable
private fun rememberServers(graph: AppGraph): List<ServerAccount> {
    val servers by graph.serverRefs.servers.collectAsStateWithLifecycle()
    return servers.map { it.account }
}
