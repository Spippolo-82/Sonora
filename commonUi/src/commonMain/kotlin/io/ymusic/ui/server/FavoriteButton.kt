package io.ymusic.ui.server

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignColors
import io.ymusic.ui.HoldRatingStar
import io.ymusic.ui.ItemMarkState
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberItemMark
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.favorite_add
import io.ymusic.ui.resources.favorite_remove
import org.jetbrains.compose.resources.stringResource

/** The stars, then the heart, of the song playing, side by side as beside its title. */
@Composable
internal fun MarkButtons(coordinator: PlaybackCoordinator, iconSize: Dp = 24.dp, hitSize: Dp = 40.dp) {
    val mark = rememberPlayingMark(coordinator)
    Row(verticalAlignment = Alignment.CenterVertically) {
        mark.rating?.let { HoldRatingStar(it, mark.rate, hitSize = hitSize, iconSize = iconSize) }
        FavoriteButton(mark, iconSize, hitSize)
    }
}

/** The heart and stars of the song playing, kept where [rememberItemMark] keeps them. */
@Composable
internal fun rememberPlayingMark(coordinator: PlaybackCoordinator): ItemMarkState {
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    return rememberItemMark(coordinator, queue.currentItem)
}

@Composable
internal fun FavoriteButton(mark: ItemMarkState, iconSize: Dp = 24.dp, hitSize: Dp = 40.dp) {
    val on = mark.liked ?: return
    ActionIcon(
        if (on) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
        stringResource(if (on) Res.string.favorite_remove else Res.string.favorite_add),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = if (on) DesignColors.Accent else DesignColors.InkMuted,
        onClick = mark.toggleLike,
    )
}
