package io.ymusic.ui.lyrics

import io.ymusic.player.PlayableItem
import io.ymusic.ui.PlaybackCoordinator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** The synced lyric line at the playhead, with the item it belongs to; null while there is none to show. */
@OptIn(ExperimentalCoroutinesApi::class)
fun PlaybackCoordinator.lyricLines(): Flow<Pair<PlayableItem, String>?> {
    val repository = LyricsRepository(graph.settings, graph.tagEditor)
    return player.queue.map { it.currentItem }.distinctUntilChanged().flatMapLatest { item ->
        if (item == null) return@flatMapLatest flowOf(null)
        val query = repository.query(item, item.displaySubtitle)
        flow { emit(repository.find(query).lyrics?.takeIf { it.synced }) }.flatMapLatest { lyrics ->
            if (lyrics == null) {
                flowOf(null)
            } else {
                combine(repository.offset(query), player.progress) { offset, progress ->
                    val shifted = lyrics.shifted(offset.toLongOrNull() ?: 0L)
                    shifted.lines.getOrNull(shifted.lineAt(progress.positionMs))?.text?.takeIf { it.isNotBlank() }?.let { item to it }
                }
            }
        }
    }.distinctUntilChanged()
}
