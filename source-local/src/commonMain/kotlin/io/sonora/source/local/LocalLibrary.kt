package io.sonora.source.local

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LibraryScanResult
import io.sonora.core.spi.LocalSource
import io.ymusic.mediascanner.MediaScanner
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import kmpcommon.log.Logger
import kmpcommon.uri.Uri
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.onEach

/**
 * The device library: [store] and what the shell can do to its folders and files.
 * [scanner] builds the platform's scanner, null when its metadata extractor is missing;
 * [deleteFile] deletes an item's file from storage (null where the shell cannot).
 */
class LocalLibrary(
    val store: BetterMediaStore,
    private val scanner: (suspend () -> MediaScanner?)? = null,
    private val deleteFile: (suspend (MediaStoreItem) -> Unit)? = null,
    private val logger: Logger? = null,
) {
    val canScan: Boolean get() = scanner != null
    val canDelete: Boolean get() = deleteFile != null

    /** Scans each root of [uris] into [store], reporting the running file count, and sums how each ended. */
    suspend fun scan(uris: List<Uri>, onProgress: (scanned: Int) -> Unit): LibraryScanResult {
        val engine = checkNotNull(scanner) { "this shell cannot scan" }() ?: return LibraryScanResult.ExtractorMissing
        var scanned = 0
        var added = 0
        var updated = 0
        var deleted = 0
        var failed = 0
        for (uri in uris) {
            val progress = engine.scan(uri).onEach { onProgress(scanned + it.scanned) }.last()
            progress.errors.forEach { logger?.fork("library-scan")?.log(Logger.Level.WARN, "scan error at ${it.uri}", it.cause) }
            scanned += progress.scanned
            added += progress.added
            updated += progress.updated
            deleted += progress.deleted
            failed += progress.errors.size
        }
        return LibraryScanResult.Done(scanned, added, updated, deleted, failed)
    }

    /** Re-scans [folderUri] (and its children) in place, or every already-added root when null. */
    suspend fun rescan(folderUri: String?, onProgress: (scanned: Int) -> Unit): LibraryScanResult {
        val uris = if (folderUri != null) {
            listOf(Uri.parse(folderUri))
        } else {
            val roots = store.childBuckets(null)
            if (roots.isEmpty()) return LibraryScanResult.NoFolders
            roots.map { it.uri }
        }
        return scan(uris, onProgress)
    }

    suspend fun deleteFromDisk(track: MediaUri) {
        val delete = checkNotNull(deleteFile) { "this shell cannot delete files" }
        delete(checkNotNull(item(track)) { "no library item for $track" })
    }

    /** The library item of [track], named by its id or, as playback names it, by its file. */
    suspend fun item(track: MediaUri): MediaStoreItem? = when (track.sourceType) {
        LocalSource.FILE_TYPE -> store.findItemByUri(Uri.parse(track.entityId))
        else -> itemId(track)?.let { store.findItem(it) }
    }
}

internal fun itemId(track: MediaUri): Long? = track.localId(MediaEntityType.Track)?.toLongOrNull()
