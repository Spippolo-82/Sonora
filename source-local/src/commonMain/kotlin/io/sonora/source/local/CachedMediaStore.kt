package io.sonora.source.local

import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.BucketDraft
import io.ymusic.mediastore.model.MediaItemDraft
import io.ymusic.mediastore.model.MediaStoreBucket
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.mediastore.model.Playlist
import io.ymusic.mediastore.model.PlaylistItem
import io.ymusic.mediastore.model.PlaylistItemDetail
import io.ymusic.mediastore.model.PlaylistSnapshot
import kmpcommon.uri.Uri
import kmpcommon.uri.canonicalString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile

/**
 * [store] with its whole-library list kept between changes, so the many readers of [allItems] share one read.
 * Writes go through this instance: one made on [store] itself is noticed only when its change event arrives.
 * The files [leaveOut] names, the podcast episodes downloaded, are in their folder but not among the songs.
 */
class CachedMediaStore(private val store: BetterMediaStore, scope: CoroutineScope) : BetterMediaStore {
    private data class Gate(val writers: Int = 0, val version: Long = 0)

    private class Snapshot(val version: Long, val items: List<MediaStoreItem>)

    private val gate = MutableStateFlow(Gate())
    private val leftOut = MutableStateFlow(emptySet<String>())

    @Volatile
    private var snapshot: Snapshot? = null

    init {
        scope.launch { store.itemsChanges().collect { gate.update { it.copy(version = it.version + 1) } } }
    }

    // While a write runs the list is read from the store: its change event reaches readers before the write returns here.
    private suspend fun <T> writing(write: suspend () -> T): T {
        gate.update { it.copy(writers = it.writers + 1) }
        try {
            return write()
        } finally {
            gate.update { Gate(it.writers - 1, it.version + 1) }
        }
    }

    /** Keeps [files], by address, out of [allItems] from now on, in place of the ones before. */
    fun leaveOut(files: Set<String>) {
        val named = files.mapTo(HashSet()) { Uri.parse(it).canonicalString() }
        if (leftOut.value == named) return
        leftOut.value = named
        gate.update { it.copy(version = it.version + 1) }
    }

    private suspend fun songs(): List<MediaStoreItem> {
        val hidden = leftOut.value
        return if (hidden.isEmpty()) store.allItems() else store.allItems().filter { it.uri.canonicalString() !in hidden }
    }

    override suspend fun allItems(): List<MediaStoreItem> {
        val before = gate.value
        if (before.writers > 0) return songs()
        snapshot?.takeIf { it.version == before.version }?.let { return it.items }
        val items = songs()
        if (gate.value == before) snapshot = Snapshot(before.version, items)
        return items
    }

    override suspend fun upsertBucket(draft: BucketDraft): MediaStoreBucket = store.upsertBucket(draft)

    override suspend fun setBucketAlias(bucketId: Long, alias: String?) = store.setBucketAlias(bucketId, alias)

    override suspend fun setBucketExcluded(bucketId: Long, excluded: Boolean) = writing { store.setBucketExcluded(bucketId, excluded) }

    override suspend fun excludedBucketUris(): Set<Uri> = store.excludedBucketUris()

    override suspend fun findBucket(bucketId: Long): MediaStoreBucket? = store.findBucket(bucketId)

    override suspend fun findBucketByUri(uri: Uri): MediaStoreBucket? = store.findBucketByUri(uri)

    override suspend fun childBuckets(parentId: Long?): List<MediaStoreBucket> = store.childBuckets(parentId)

    override suspend fun allBuckets(): List<MediaStoreBucket> = store.allBuckets()

    override suspend fun deleteBucket(bucketId: Long, hard: Boolean) = writing { store.deleteBucket(bucketId, hard) }

    override suspend fun upsertItem(bucketId: Long?, draft: MediaItemDraft): MediaStoreItem = writing { store.upsertItem(bucketId, draft) }

    override suspend fun findItem(itemId: Long): MediaStoreItem? = store.findItem(itemId)

    override suspend fun findItemByUri(uri: Uri): MediaStoreItem? = store.findItemByUri(uri)

    override suspend fun findItemsByVideoId(videoId: String): List<MediaStoreItem> = store.findItemsByVideoId(videoId)

    override suspend fun youtubeVideoIds(): Set<String> = store.youtubeVideoIds()

    override suspend fun itemsInBucket(bucketId: Long?): List<MediaStoreItem> = store.itemsInBucket(bucketId)

    override suspend fun deleteItem(itemId: Long, hard: Boolean) = writing { store.deleteItem(itemId, hard) }

    override suspend fun relocateItem(itemId: Long, uri: Uri) = writing { store.relocateItem(itemId, uri) }

    override suspend fun purgeDeletedItems(olderThan: Long): Int = writing { store.purgeDeletedItems(olderThan) }

    override suspend fun createPlaylist(name: String): Playlist = store.createPlaylist(name)

    override suspend fun renamePlaylist(playlistId: Long, name: String) = store.renamePlaylist(playlistId, name)

    override suspend fun deletePlaylist(playlistId: Long) = store.deletePlaylist(playlistId)

    override suspend fun playlists(): List<Playlist> = store.playlists()

    override suspend fun addToPlaylist(playlistId: Long, items: List<MediaStoreItem>) = store.addToPlaylist(playlistId, items)

    override suspend fun addCodesToPlaylist(playlistId: Long, codes: List<String>) = store.addCodesToPlaylist(playlistId, codes)

    override suspend fun removeCodesFromPlaylist(playlistId: Long, codes: Collection<String>) = store.removeCodesFromPlaylist(playlistId, codes)

    override suspend fun reorderPlaylist(playlistId: Long, orderedCodes: List<String>) = store.reorderPlaylist(playlistId, orderedCodes)

    override suspend fun restorePlaylists(snapshots: List<PlaylistSnapshot>, replaceAll: Boolean) = store.restorePlaylists(snapshots, replaceAll)

    override suspend fun playlistItems(playlistId: Long): List<PlaylistItem> = store.playlistItems(playlistId)

    override suspend fun playlistItemDetails(playlistId: Long): List<PlaylistItemDetail> = store.playlistItemDetails(playlistId)

    override fun itemsChanges(): Flow<Unit> = merge(store.itemsChanges(), leftOut.drop(1).map { })

    override fun bucketsChanges(): Flow<Unit> = store.bucketsChanges()

    override fun playlistChanges(playlistId: Long): Flow<List<PlaylistItem>> = store.playlistChanges(playlistId)
}
