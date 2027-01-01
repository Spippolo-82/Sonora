package io.ymusic.ui.server

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.marks.SourceMarks
import io.sonora.core.marks.likedUris
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerSource
import io.sonora.core.spi.server.SongSort
import io.ymusic.ui.DesignColors
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.hueTints
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.ItemMark
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.mix_favorites
import io.ymusic.ui.resources.mix_most_played
import io.ymusic.ui.resources.mix_radio
import io.ymusic.ui.resources.mix_random
import io.ymusic.ui.resources.mix_recent
import io.ymusic.ui.resources.mix_rediscover
import io.ymusic.ui.resources.server_mixes
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A ready-made queue drawn from the server's own play counts, favorites and additions; [Radio] grows from one song. */
enum class SmartMix(val title: StringResource, val icon: ImageVector, val needs: AlbumSort?) {
    Radio(Res.string.mix_radio, Symbols.Outlined.Radio, null),
    Random(Res.string.mix_random, Symbols.Outlined.Shuffle, AlbumSort.Random),
    MostPlayed(Res.string.mix_most_played, Symbols.Outlined.TrendingUp, AlbumSort.MostPlayed),
    Rediscover(Res.string.mix_rediscover, Symbols.Outlined.History, AlbumSort.MostPlayed),
    Favorites(Res.string.mix_favorites, Symbols.Outlined.FavoriteBorder, AlbumSort.Starred),
    RecentlyAdded(Res.string.mix_recent, Symbols.Outlined.NewReleases, AlbumSort.Recent),
}

/**
 * The songs of [mix], shuffled where order means nothing. Rediscover takes the albums just below the most played
 * ones: favorites of old that no longer top the counts. Favorites takes the songs with a heart, [marks] holding those
 * the server does not know of, and the favorite albums' songs where no song has one. [seedSongId] is the song a radio
 * grows from.
 */
suspend fun MusicServer.mixSongs(mix: SmartMix, marks: SourceMarks, seedSongId: String? = null): List<ServerSong> = when (mix) {
    SmartMix.Radio -> seedSongId?.let { similarSongs(it, RADIO_SIZE) }.orEmpty()
    SmartMix.Random -> songsOf(albums(AlbumSort.Random, 0, 12)).shuffled().take(MIX_SIZE)
    SmartMix.MostPlayed -> songsOf(albums(AlbumSort.MostPlayed, 0, 12)).shuffled().take(MIX_SIZE)
    SmartMix.Rediscover -> songsOf(albums(AlbumSort.MostPlayed, 12, 48).shuffled().take(10)).shuffled().take(MIX_SIZE)
    SmartMix.Favorites -> favoriteSongs(marks.all()).ifEmpty {
        if (AlbumSort.Starred in albumSorts) songsOf(albums(AlbumSort.Starred, 0, 30)) else emptyList()
    }.shuffled().take(MIX_SIZE * 2)
    SmartMix.RecentlyAdded -> songsOf(albums(AlbumSort.Recent, 0, 8)).take(MIX_SIZE * 2)
}

/** Whether [mix] has something to draw from here; [hearts] are the ones kept on this device. */
fun MusicServer.offers(mix: SmartMix, hearts: List<MediaUri>): Boolean =
    mix.needs == null || mix.needs in albumSorts || (mix == SmartMix.Favorites && (listsFavoriteSongs || hearts.any { isSongHere(it) }))

private fun MusicServer.isSongHere(uri: MediaUri) =
    uri.entityType == MediaEntityType.Track && uri.sourceType == ServerSource.SOURCE_TYPE && uri.instanceId == ServerSource.instanceId(account)

private suspend fun MusicServer.favoriteSongs(marks: Map<String, ItemMark>): List<ServerSong> = coroutineScope {
    val sort = if (SongSort.Random in songSorts) SongSort.Random else SongSort.Recent
    val listed = if (listsFavoriteSongs) songs(sort, LibraryFilter(starred = true), 0, MIX_SIZE * 2) else emptyList()
    fun markOf(id: String) = marks[SourceMarks.keyOf(ServerSource.uri(account, MediaEntityType.Track, id))]
    val known = listed.mapTo(HashSet()) { it.id }
    val gate = Semaphore(4)
    val kept = marks.likedUris()
        .filter { isSongHere(it) && it.entityId !in known && (!listsFavoriteSongs || markOf(it.entityId)?.likeWaiting == true) }
        .shuffled().take(MIX_SIZE * 2)
        .map { uri -> async { gate.withPermit { song(uri.entityId) } } }.awaitAll().filterNotNull()
    listed.filter { song -> markOf(song.id)?.let { it.liked || !it.likeWaiting } != false } + kept
}

private suspend fun MusicServer.songsOf(albums: List<ServerAlbum>): List<ServerSong> {
    val gate = Semaphore(4)
    return coroutineScope {
        albums.map { album -> async { gate.withPermit { albumSongs(album.id) } } }.awaitAll().flatten().distinctBy { it.id }
    }
}

private const val MIX_SIZE = 60
private const val RADIO_SIZE = 50

/** The Home shelf of mixes; [busy] is the mix being put together, [radioSeed] whether there is a song to grow a radio from. */
@Composable
internal fun MixShelf(server: MusicServer, marks: SourceMarks, radioSeed: Boolean, busy: SmartMix?, onMix: (SmartMix) -> Unit) {
    val hearts by remember(marks) { marks.hearts() }.collectAsState(emptyList())
    val mixes = SmartMix.entries.filter { mix -> server.offers(mix, hearts) && (mix != SmartMix.Radio || radioSeed) }
    if (mixes.isEmpty()) return
    io.sonora.core.design.ShelfHeader(stringResource(Res.string.server_mixes))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(mixes, key = { it.name }) { mix -> MixTile(mix, busy == mix, enabled = busy == null) { onMix(mix) } }
    }
}

@Composable
private fun MixTile(mix: SmartMix, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val accent = DesignColors.Accent
    val hue = remember(mix, accent) { hueTints(accent, SmartMix.entries.size)[mix.ordinal] }
    Column(
        Modifier.size(TILE).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.85f), hue.copy(alpha = 0.85f))))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.fillMaxWidth()) {
            if (busy) {
                PageLoadingIndicator(Modifier.size(24.dp), color = Color.White)
            } else {
                Icon(mix.icon, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
        Text(
            stringResource(mix.title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Start),
        )
    }
}

private val TILE = 132.dp
