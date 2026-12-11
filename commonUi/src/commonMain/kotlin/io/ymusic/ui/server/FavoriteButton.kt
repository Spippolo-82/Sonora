package io.ymusic.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignColors
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberItemMark
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.favorite_add
import io.ymusic.ui.resources.favorite_remove
import org.jetbrains.compose.resources.stringResource

/** The heart for the song playing, kept where [rememberItemMark] keeps it. */
@Composable
internal fun FavoriteButton(coordinator: PlaybackCoordinator, iconSize: Dp = 24.dp, hitSize: Dp = 40.dp) {
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    val mark = rememberItemMark(coordinator, queue.currentItem)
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
