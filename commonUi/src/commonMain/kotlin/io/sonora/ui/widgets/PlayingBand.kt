package io.sonora.ui.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaRowPadding
import io.ymusic.player.PlayableItem

private val BandInset = 8.dp
private val BandShape = RoundedCornerShape(16.dp)

/** The tonal band behind the song a list is playing now; with it the row takes [PlayingBandPadding]. */
@Composable
internal fun Modifier.playingBand(playing: Boolean): Modifier =
    if (playing) padding(horizontal = BandInset).clip(BandShape).background(MaterialTheme.colorScheme.secondaryContainer) else this

/** [MediaRowPadding] less the band's inset, so a playing row's content keeps its place. */
internal val PlayingBandPadding = PaddingValues(start = 16.dp - BandInset, end = 0.dp, top = 6.dp, bottom = 6.dp)

/** The item the player is on, for song lists to mark it. */
internal val LocalPlayingItem = compositionLocalOf<PlayableItem?> { null }
