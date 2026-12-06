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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import io.ymusic.ui.DesignColors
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
    Radio(Res.string.mix_radio, Icons.Outlined.Radio, null),
    Random(Res.string.mix_random, Icons.Outlined.Shuffle, AlbumSort.Random),
    MostPlayed(Res.string.mix_most_played, Icons.Outlined.TrendingUp, AlbumSort.MostPlayed),
    Rediscover(Res.string.mix_rediscover, Icons.Outlined.History, AlbumSort.MostPlayed),
    Favorites(Res.string.mix_favorites, Icons.Outlined.FavoriteBorder, AlbumSort.Starred),
    RecentlyAdded(Res.string.mix_recent, Icons.Outlined.NewReleases, AlbumSort.Recent),
}

/**
 * The songs of [mix], shuffled where order means nothing. Rediscover takes the albums just below the most played
 * ones: favorites of old that no longer top the counts. [seedSongId] is the song a radio grows from.
 */
suspend fun MusicServer.mixSongs(mix: SmartMix, seedSongId: String? = null): List<ServerSong> = when (mix) {
    SmartMix.Radio -> seedSongId?.let { similarSongs(it, RADIO_SIZE) }.orEmpty()
    SmartMix.Random -> songsOf(albums(AlbumSort.Random, 0, 12)).shuffled().take(MIX_SIZE)
    SmartMix.MostPlayed -> songsOf(albums(AlbumSort.MostPlayed, 0, 12)).shuffled().take(MIX_SIZE)
    SmartMix.Rediscover -> songsOf(albums(AlbumSort.MostPlayed, 12, 48).shuffled().take(10)).shuffled().take(MIX_SIZE)
    SmartMix.Favorites -> songsOf(albums(AlbumSort.Starred, 0, 30)).shuffled().take(MIX_SIZE * 2)
    SmartMix.RecentlyAdded -> songsOf(albums(AlbumSort.Recent, 0, 8)).take(MIX_SIZE * 2)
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
internal fun MixShelf(server: MusicServer, radioSeed: Boolean, busy: SmartMix?, onMix: (SmartMix) -> Unit) {
    val mixes = SmartMix.entries.filter { mix -> (mix.needs == null || mix.needs in server.albumSorts) && (mix != SmartMix.Radio || radioSeed) }
    if (mixes.isEmpty()) return
    Text(
        stringResource(Res.string.server_mixes),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
    )
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(mixes, key = { it.name }) { mix -> MixTile(mix, busy == mix, enabled = busy == null) { onMix(mix) } }
    }
}

@Composable
private fun MixTile(mix: SmartMix, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val accent = DesignColors.Accent
    val hue = remember(mix) { TILE_TINTS[mix.ordinal % TILE_TINTS.size] }
    Column(
        Modifier.size(TILE).clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.85f), hue.copy(alpha = 0.85f))))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.fillMaxWidth()) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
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
private val TILE_TINTS = listOf(Color(0xFF3949AB), Color(0xFF00897B), Color(0xFF8E24AA), Color(0xFFF4511E), Color(0xFF6D4C41), Color(0xFF1E88E5))
