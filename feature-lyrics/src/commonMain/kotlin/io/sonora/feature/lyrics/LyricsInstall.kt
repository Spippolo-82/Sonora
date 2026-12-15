package io.sonora.feature.lyrics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.NowPlayingActionSlot
import io.sonora.core.design.NowPlayingLineSlot
import io.sonora.core.design.NowPlayingPanel
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.Lyrics
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.LyricsFeature
import io.sonora.core.spi.PlaybackControl
import io.sonora.core.spi.SourceRegistry
import io.sonora.feature.lyrics.resources.Res
import io.sonora.feature.lyrics.resources.lyrics_title
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.StringResource

internal const val LYRICS_FEATURE = "lyrics"

/**
 * Installs lyrics for the platform shell: the [LyricsFeature], Now Playing's lyrics button with its
 * panel (also the desktop side panel's tab), and the sung line under the artwork.
 */
fun installLyrics(features: FeatureRegistry, sources: SourceRegistry, ui: UiExtensionRegistry, settings: SettingsStore, log: Logger?) {
    val repository = LyricsRepository(settings, features, sources)
    features.install<LyricsFeature>(LyricsLineFeed(features, repository))
    ui.register(LyricsAction(features, repository, settings, log))
    ui.register(LyricsLine(features, repository))
}

private class LyricsLineFeed(private val features: FeatureRegistry, private val repository: LyricsRepository) : LyricsFeature {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun currentLine(): Flow<Pair<Any, String>?> = features.observe<PlaybackControl>().flatMapLatest { control ->
        if (control == null) return@flatMapLatest flowOf(null)
        control.nowPlaying.distinctUntilChanged { old, new -> old?.entry == new?.entry }.flatMapLatest { item ->
            if (item == null) return@flatMapLatest flowOf(null)
            val query = repository.query(item)
            flow { emit(repository.find(query).lyrics?.takeIf { it.synced }) }.flatMapLatest { lyrics ->
                if (lyrics == null) {
                    flowOf(null)
                } else {
                    combine(repository.offset(query), control.head) { offset, head ->
                        val shifted = lyrics.shifted(offset.toLongOrNull() ?: 0L)
                        shifted.lines.getOrNull(shifted.lineAt(head.positionMs))?.text?.takeIf { it.isNotBlank() }?.let { item.entry to it }
                    }
                }
            }
        }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun nowPlayingLyrics(): Flow<Pair<MediaUri, Lyrics>?> = features.observe<PlaybackControl>().flatMapLatest { control ->
        if (control == null) return@flatMapLatest flowOf<Pair<MediaUri, Lyrics>?>(null)
        control.nowPlaying.distinctUntilChanged { old, new -> old?.entry == new?.entry }.flatMapLatest { item ->
            val uri = item?.track?.uri ?: return@flatMapLatest flowOf<Pair<MediaUri, Lyrics>?>(null)
            flow<Pair<MediaUri, Lyrics>?> { emit(repository.find(repository.query(item)).lyrics?.takeIf { it.lines.isNotEmpty() }?.let { uri to it }) }
        }
    }.distinctUntilChanged()

    override suspend fun lyricsOf(track: CanonicalTrack): Lyrics? {
        val query = LyricsQuery(
            title = track.title,
            artist = track.artists.firstOrNull()?.name,
            album = track.album?.title,
            durationMs = track.durationMs,
            sourceTrack = track,
        )
        return repository.find(query).lyrics?.takeIf { it.lines.isNotEmpty() }
    }
}

private class LyricsAction(
    private val features: FeatureRegistry,
    private val repository: LyricsRepository,
    private val settings: SettingsStore,
    private val log: Logger?,
) : NowPlayingActionSlot {
    override val id = LYRICS_FEATURE
    override val ownerId = LYRICS_FEATURE
    override val icon: ImageVector get() = LyricsIcon
    override val label: StringResource = Res.string.lyrics_title

    override val panel = object : NowPlayingPanel {
        @Composable
        override fun Content(showTitle: Boolean, modifier: Modifier) {
            val control = remember(features) { features.get<PlaybackControl>() } ?: return
            LyricsPane(control, repository, settings, log, showTitle, modifier)
        }
    }
}

private class LyricsLine(private val features: FeatureRegistry, private val repository: LyricsRepository) : NowPlayingLineSlot {
    override val id = LYRICS_FEATURE
    override val ownerId = LYRICS_FEATURE

    @Composable
    override fun Content(modifier: Modifier) {
        val control = remember(features) { features.get<PlaybackControl>() } ?: return
        CurrentLyricLine(control, repository, modifier)
    }
}
