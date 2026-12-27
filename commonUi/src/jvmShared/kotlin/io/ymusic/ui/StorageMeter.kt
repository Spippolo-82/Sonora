package io.ymusic.ui

import kmpcommon.WorkerThread
import kmpcommon.log.Logger
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.BasicFileAttributes

private val NAMED = mapOf(
    "player-cache" to StorageCategory.PlayerCache,
    "yt_segments" to StorageCategory.PlayerCache,
    "stream-cache" to StorageCategory.StreamCache,
    "exoplayer_internal" to StorageCategory.StreamCache,
    "image-source-cache" to StorageCategory.Images,
    "image-scaled-cache" to StorageCategory.Images,
    "image-scaled-cache-transient" to StorageCategory.Images,
    "image-cover-cache" to StorageCategory.Images,
    "image-variants" to StorageCategory.Images,
    "http-cache" to StorageCategory.WebCache,
    "media_store" to StorageCategory.Library,
    "media-store" to StorageCategory.Library,
    "play-history" to StorageCategory.History,
    "sponsor-block" to StorageCategory.History,
    "downloads" to StorageCategory.Downloads,
    "download_segments" to StorageCategory.Downloads,
    "download-segments" to StorageCategory.Downloads,
    "download-work" to StorageCategory.Downloads,
    "logs" to StorageCategory.Logs,
    "engine-js" to StorageCategory.AppParts,
    "player-js" to StorageCategory.AppParts,
    "update" to StorageCategory.Updates,
)

/** A database's files ("x.db", "x.db-wal", "x.db-journal") share the name before ".db". */
private fun nameKey(name: String) = name.substringBefore(".db")

private const val LOGGED_OTHERS = 10

/**
 * The size of everything under [roots], by [StorageCategory]: a known file or folder name claims its whole subtree,
 * anything else is [StorageCategory.Other]. Symbolic links are not followed. The largest unclaimed entries go to
 * [log], relative to their root, so a report shows what Other holds.
 */
@WorkerThread
fun measureStorage(roots: List<File>, log: Logger?): List<StorageUsage> {
    val totals = HashMap<StorageCategory, Long>()
    val counts = HashMap<StorageCategory, Int>()
    val others = ArrayList<Pair<String, Long>>()
    fun add(category: StorageCategory, size: Pair<Long, Int>) {
        totals[category] = (totals[category] ?: 0L) + size.first
        counts[category] = (counts[category] ?: 0) + size.second
    }
    fun walk(root: File, dir: File) {
        val children = dir.listFiles() ?: return
        for (child in children) {
            val attrs = try {
                Files.readAttributes(child.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
            } catch (e: java.io.IOException) {
                log?.log(Logger.Level.INFO, "storage: unreadable entry skipped", e)
                continue
            }
            if (attrs.isSymbolicLink) continue
            val named = NAMED[nameKey(child.name)]
            when {
                named != null -> add(named, if (attrs.isDirectory) treeSize(child, log) else attrs.size() to 1)
                attrs.isDirectory -> walk(root, child)
                else -> {
                    add(StorageCategory.Other, attrs.size() to 1)
                    others += child.relativeTo(root).path to attrs.size()
                }
            }
        }
    }
    roots.distinct().filter { it.isDirectory }.forEach { walk(it, it) }
    others.sortedByDescending { it.second }.take(LOGGED_OTHERS).takeIf { it.isNotEmpty() }?.let { top ->
        log?.log(Logger.Level.INFO, "storage: largest unclaimed files " + top.joinToString { "${it.first}=${it.second}" })
    }
    log?.log(Logger.Level.INFO, "storage: " + totals.entries.sortedBy { it.key.ordinal }.joinToString { "${it.key}=${it.value}" })
    return StorageCategory.entries.mapNotNull { c -> totals[c]?.let { StorageUsage(c, it, counts[c] ?: 0) } }
}

/** Bytes and number of files under [dir]. */
private fun treeSize(dir: File, log: Logger?): Pair<Long, Int> {
    var total = 0L
    var files = 0
    try {
        Files.walk(dir.toPath()).use { paths ->
            paths.forEach { p ->
                val attrs = Files.readAttributes(p, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
                if (attrs.isRegularFile) {
                    total += attrs.size()
                    files++
                }
            }
        }
    } catch (e: Exception) {
        log?.log(Logger.Level.INFO, "storage: part of a folder could not be measured", e)
    }
    return total to files
}
