package io.sonora.ui.sources

import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.SourceQueries
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerSource
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.activeSourceKeys
import io.ymusic.ui.serverSourceKey

/**
 * The sources the app offers, in the menu's order, and the ones switched on, keyed like
 * [io.ymusic.settings.AppSettings.activeSources]; with none of the offered ones stored, every one is on.
 */
internal class ActiveSources(val offered: List<String>, val on: Set<String>) {
    fun isOn(key: String): Boolean = key in on

    fun isOn(account: ServerAccount): Boolean = isOn(serverSourceKey(account))

    val youtube: Boolean get() = isOn(AppSource.YouTube.key)

    val youtubeMusic: Boolean get() = isOn(AppSource.YouTubeMusic.key)

    val local: Boolean get() = isOn(AppSource.Local.key)

    val podcasts: Boolean get() = isOn(AppSource.Podcasts.key)

    /** Home and Library merge every source's pages while more than one is on, or one with no Home and Library of its own. */
    val merged: Boolean get() = on.size > 1 || on.any(::isOtherSourceKey)

    fun without(vararg keys: String): ActiveSources = ActiveSources(offered, on - keys.toSet())

    /** The [AppSource]s offered besides the servers, in order. */
    val appSources: List<AppSource> get() = offered.mapNotNull(AppSource::of)

    /** Each entry whose key is on, built in the order given; an entry that builds nothing is left out. */
    fun <T : Any> build(vararg entries: Pair<String?, () -> T?>): List<T> =
        entries.mapNotNull { (key, make) -> if (key != null && isOn(key)) make() else null }

    companion object {
        /**
         * YouTube and YouTube Music are the shell's own engine and always offered; the device library only where the shell registered
         * its source; [podcasts] where the podcasts feature has a Library tab; then every added server and the
         * [others], by key.
         */
        fun offered(queries: SourceQueries, podcasts: Boolean, servers: List<ServerAccount>, others: List<String> = emptyList()): List<String> = buildList {
            add(AppSource.YouTube.key)
            add(AppSource.YouTubeMusic.key)
            if (queries.isRegistered(LocalSource.SOURCE_TYPE, LocalSource.INSTANCE_ID)) add(AppSource.Local.key)
            if (podcasts) add(AppSource.Podcasts.key)
            servers.forEach { add(serverSourceKey(it)) }
            addAll(others)
        }

        /** The one source [key], for its own pages. */
        fun only(key: String) = ActiveSources(listOf(key), setOf(key))

        fun of(stored: String, offered: List<String>): ActiveSources =
            ActiveSources(offered, activeSourceKeys(stored).filter { it in offered }.ifEmpty { offered }.toSet())
    }
}

/** Whether the source of [uri] is on; one that is gone is not. */
internal fun ActiveSources.shows(graph: AppGraph, uri: MediaUri): Boolean = when (uri.sourceType) {
    LocalSource.SOURCE_TYPE, LocalSource.FILE_TYPE -> local
    YouTubeSource.SOURCE_TYPE -> youtube || youtubeMusic
    ServerSource.SOURCE_TYPE -> graph.servers.accounts().any { ServerSource.instanceId(it) == uri.instanceId && isOn(it) }
    else -> graph.core.sources[uri.sourceType, uri.instanceId] != null
}
