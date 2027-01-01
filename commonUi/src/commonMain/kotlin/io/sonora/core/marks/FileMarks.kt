package io.sonora.core.marks

import io.sonora.core.spi.LocalSource
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.playhistory.ItemMarks
import io.ymusic.ui.playhistory.MarkFiles
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the hearts and stars of device songs on their files: a mark is kept under the file's address, so when that is
 * gone from the library and a file holding the same song is there, the mark moves to it.
 */
internal class FileMarks(private val kept: ItemMarks, private val files: MarkFiles, private val store: BetterMediaStore, private val log: Logger?) {
    private val matching = Mutex()

    /** Matches the marks with the library now and after every change to either. */
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) {
        scope.launch {
            merge(store.itemsChanges(), kept.changes().map { marks -> marks.keys.filter(::isFile).toSet() }.distinctUntilChanged().map { })
                .debounce(SETTLE_MS)
                .collect {
                    try {
                        match()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log?.fork("files")?.log(Logger.Level.WARN, "the marks could not be matched with the library's files", e)
                    }
                }
        }
    }

    /** What each marked file holds, by its mark's key. */
    suspend fun codes(): Map<String, String> {
        match()
        return files.all()
    }

    /** Takes in what the files behind marks from another device hold, then finds those files here. */
    suspend fun adopt(codes: Map<String, String>) {
        codes.forEach { (key, code) -> files.put(key, code) }
        match()
    }

    suspend fun match() = matching.withLock {
        val all = kept.all()
        val marked = all.filterValues { it.liked || it.rating > 0 }.keys.filter(::isFile)
        val known = files.all()
        (known.keys - marked.toSet()).forEach { files.remove(it) }
        if (marked.isEmpty()) return@withLock
        val songs = store.allItems()
        val byKey = songs.associateBy(::keyOf)
        val free = songs.filter { it.fileSize > 0 && keyOf(it) !in all }.groupByTo(HashMap(), { it.playlistCode }, ::keyOf)
        for (key in marked) {
            val here = byKey[key]
            if (here != null) {
                if (here.fileSize > 0 && known[key] != here.playlistCode) files.put(key, here.playlistCode)
                continue
            }
            val code = known[key] ?: continue
            val moved = free[code]?.removeFirstOrNull() ?: continue
            kept.move(key, moved)
            files.put(moved, code)
            files.remove(key)
        }
    }

    private fun isFile(key: String): Boolean = SourceMarks.uriOf(key)?.sourceType == LocalSource.FILE_TYPE

    private fun keyOf(song: MediaStoreItem): String = LocalSource.fileUri(song.uri.toString())?.let(SourceMarks::keyOf).orEmpty()

    private companion object {
        const val SETTLE_MS = 3_000L
    }
}
