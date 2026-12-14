package io.sonora.core

import io.sonora.core.spi.AppFeatureComponent
import io.sonora.core.spi.FeatureRegistry
import io.ymusic.download.DownloadService
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.ui.AppGraph
import io.ymusic.ui.cast.CastPlatform
import io.ymusic.ui.connect.ConnectTransport
import io.ymusic.ui.playhistory.PlayHistoryStore

/** The device's own music library. */
class DeviceLibraryFeature(val store: BetterMediaStore) : AppFeatureComponent

class DownloadsFeature(val service: DownloadService) : AppFeatureComponent

class CastFeature(val platform: CastPlatform) : AppFeatureComponent

/** Pairing and talking with the user's other Sonora devices. */
class ConnectFeature(val transport: ConnectTransport) : AppFeatureComponent

/** Listens, Play again, hearts and stars kept on this device. */
class PlayHistoryFeature(val store: PlayHistoryStore) : AppFeatureComponent

/** The YouTube sign-in browser; desktop shells have none. */
object LoginBrowserFeature : AppFeatureComponent

/** Installs a component for every optional service [graph] was built with. */
internal fun FeatureRegistry.installPlatformFeatures(graph: AppGraph) {
    graph.mediaStore?.let { install(DeviceLibraryFeature(it)) }
    graph.downloads?.let { install(DownloadsFeature(it)) }
    graph.castPlatform?.let { install(CastFeature(it)) }
    graph.connectTransport?.let { install(ConnectFeature(it)) }
    graph.playHistory?.let { install(PlayHistoryFeature(it)) }
    if (graph.loginBrowser != null) install(LoginBrowserFeature)
    graph.tagEditor?.let { install<io.sonora.core.spi.TagEditorFeature>(it) }
}
