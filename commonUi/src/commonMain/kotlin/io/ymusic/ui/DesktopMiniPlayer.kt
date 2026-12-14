package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.nowplaying.MiniArtTile
import io.sonora.ui.nowplaying.showsVideoIn
import io.ymusic.player.PlayableItem

/** How a window too small for the pages shows the player instead. */
internal enum class MiniPlayer {
    Off,

    /** Cover beside the details over the controls, or the controls alone. */
    Short,

    /** Cover above the details and the controls. */
    Tall,
    ;

    companion object {
        fun of(width: Dp, height: Dp) = when {
            height < MiniMaxHeight -> Short
            width < MiniMaxWidth -> Tall
            else -> Off
        }
    }
}

private val MiniMaxWidth = 360.dp
private val MiniMaxHeight = 240.dp
private val MiniStripHeight = 88.dp
private val MiniPaneMinHeight = 64.dp
private val MiniArtShape = RoundedCornerShape(10.dp)

/** The whole window as the player, when it is too small for the pages; covers and blocks what is under it. */
@Composable
internal fun DesktopMiniPlayer(
    coordinator: PlaybackCoordinator,
    mode: MiniPlayer,
    surface: (@Composable (Modifier) -> Unit)?,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    val item = queue.currentItem ?: return
    val ratio = if (showsVideoIn(coordinator, surface)) 16f / 9f else 1f
    BoxWithConstraints(
        modifier.fillMaxSize()
            .background(DesignColors.Surface)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        val showPane = mode == MiniPlayer.Tall || maxHeight >= MiniStripHeight + MiniPaneMinHeight
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
            when {
                mode == MiniPlayer.Tall -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        MiniArtTile(
                            coordinator,
                            item,
                            surface,
                            onExpand,
                            Modifier.aspectRatio(ratio).clip(MiniArtShape),
                        )
                    }
                    Spacer(Modifier.size(8.dp))
                    MiniDetails(coordinator, item, TextAlign.Center, Modifier.fillMaxWidth())
                }
                showPane -> Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiniArtTile(
                        coordinator,
                        item,
                        surface,
                        onExpand,
                        Modifier.heightIn(max = 96.dp).aspectRatio(ratio).clip(MiniArtShape),
                    )
                    MiniDetails(coordinator, item, TextAlign.Start, Modifier.weight(1f))
                }
                else -> Spacer(Modifier.weight(1f))
            }
            BarTransport(coordinator, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MiniDetails(coordinator: PlaybackCoordinator, item: PlayableItem, align: TextAlign, modifier: Modifier) {
    val status by coordinator.player.status.collectAsStateWithLifecycle()
    Column(modifier) {
        Text(
            item.displayTitle,
            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink, textAlign = align),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        artistText(item, status)?.let {
            Text(
                it,
                style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary, textAlign = align),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
