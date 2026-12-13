package io.ymusic.ui.files

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import projectcommon.error.runSuspendCatching

/** A file whose tags could not be read: it stays in the library under its file name. */
data class FolderScanProblem(val path: String, val cause: Throwable)

/** What a scan changed; [unlisted] are the folders it could not list, whose songs it left as they were. */
class FolderScanResult(val tracks: Int, val changed: Int, val removed: Int, val unlisted: List<FolderScanProblem>, val unread: List<FolderScanProblem>)

/**
 * Walks a [RemoteFolder] and brings the index up to date: files whose size and date are unchanged keep their tags,
 * new and changed ones are read, vanished ones leave. A folder that cannot be listed keeps its songs.
 */
internal class FolderScanner(
    private val folder: RemoteFolder,
    private val index: FolderIndex,
    private val accountId: String,
    private val now: () -> Long,
) {
    suspend fun scan(onProgress: (found: Int, read: Int) -> Unit): FolderScanResult = coroutineScope {
        val previous = index.tracks(accountId).associateBy { it.path }
        val seen = HashSet<String>()
        val unlisted = ArrayList<FolderScanProblem>()
        val unread = ArrayList<FolderScanProblem>()
        val pending = ArrayList<IndexedTrack>()
        val gate = Semaphore(READERS)
        var changed = 0
        var read = 0
        val queue = ArrayDeque(listOf(""))
        while (queue.isNotEmpty()) {
            val path = queue.removeFirst()
            val entries = runSuspendCatching { folder.list(path) }.getOrElse {
                unlisted += FolderScanProblem(path, it)
                continue
            }
            val cover = coverOf(entries)
            entries.filter { it.folder }.forEach { queue.addLast(it.path) }
            val music = entries.filter { !it.folder && it.name.audioExtension() in AUDIO_EXTENSIONS }
            music.forEach { seen += it.path }
            onProgress(seen.size, read)
            val updates = music.map { entry ->
                async {
                    val before = previous[entry.path]
                    when {
                        before != null && before.size == entry.size && before.modified == entry.modified ->
                            before.takeIf { it.cover != cover }?.copy(cover = cover)
                        else -> gate.withPermit {
                            val tags = runSuspendCatching {
                                TagReader.read(entry.name, entry.size) { offset, length -> folder.read(entry.path, offset, length) }
                            }.getOrElse {
                                unread += FolderScanProblem(entry.path, it)
                                FileTags()
                            }
                            read++
                            IndexedTrack(entry.path, entry.size, entry.modified, before?.addedAt ?: now(), tags, cover)
                        }
                    }
                }
            }.awaitAll().filterNotNull()
            pending += updates
            changed += updates.size
            onProgress(seen.size, read)
            if (pending.size >= BATCH) {
                index.update(accountId, pending.toList(), emptyList())
                pending.clear()
            }
        }
        val kept = unlisted.map { it.path }
        val removed = previous.keys.filter { it !in seen && kept.none { dir -> dir.isEmpty() || it.startsWith("$dir/") } }
        index.update(accountId, pending, removed)
        FolderScanResult(seen.size, changed, removed.size, unlisted, unread)
    }

    private fun coverOf(entries: List<RemoteEntry>): String? {
        val pictures = entries.filter { !it.folder && it.name.substringAfterLast('.', "").lowercase() in PICTURE_EXTENSIONS }
        return COVER_NAMES.firstNotNullOfOrNull { name -> pictures.firstOrNull { it.name.substringBeforeLast('.').lowercase() == name } }?.path
    }

    private companion object {
        const val READERS = 4
        const val BATCH = 200
        val PICTURE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
        val COVER_NAMES = listOf("cover", "folder", "front", "album", "albumart")
    }
}
