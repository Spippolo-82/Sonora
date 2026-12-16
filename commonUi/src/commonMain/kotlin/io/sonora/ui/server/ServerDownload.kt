package io.sonora.ui.server

import io.sonora.core.spi.server.MusicServer
import io.ymusic.download.DownloadService
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ScanController
import io.ymusic.ui.hasUsableDownloadLocation
import io.ymusic.ui.pickDownloadFolder
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_download_none
import io.ymusic.ui.resources.nd_download_queued
import io.ymusic.ui.server.ServerOffline
import org.jetbrains.compose.resources.getString

/** Whether downloads have a folder to go to, asking for one where the library needs it picked. */
internal suspend fun ensureDownloadLocation(graph: AppGraph, snackbar: (String) -> Unit, scans: ScanController?): Boolean {
    val gated = graph.mediaStore != null && graph.libraryFolderPicker != null
    return !gated || hasUsableDownloadLocation(graph) || pickDownloadFolder(graph, snackbar, scans)
}

/** Queues [server]'s song [songId] for download, as a server page's Download does, and tells [snackbar] how many went. */
internal suspend fun downloadServerSong(
    graph: AppGraph,
    downloads: DownloadService,
    server: MusicServer,
    songId: String,
    snackbar: (String) -> Unit,
    scans: ScanController?,
) {
    if (!ensureDownloadLocation(graph, snackbar, scans)) return
    val queued = server.song(songId)?.let { ServerOffline.download(downloads, server, listOf(it)) } ?: 0
    snackbar(if (queued > 0) getString(Res.string.nd_download_queued, queued) else getString(Res.string.nd_download_none))
}
