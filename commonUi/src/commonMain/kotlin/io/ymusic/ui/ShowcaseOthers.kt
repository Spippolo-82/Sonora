package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.showcase_others
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** From this width a showcase lists its next items beside the one shown. */
internal val ShowcaseOthersMinWidth = 900.dp
internal val ShowcaseBigCoverMinWidth = 700.dp

private const val OTHERS_SHOWN = 3

/** The items after the page shown, each bringing its page in: what a wide window puts where a phone has only the dots. */
@Composable
internal fun <T> ShowcaseOthers(items: List<T>, pager: PagerState, key: (T) -> Any?, colors: ShowcaseColors, slide: @Composable (T) -> ShowcaseSlide) {
    val scope = rememberCoroutineScope()
    val next = (1..minOf(OTHERS_SHOWN, items.size - 1)).map { (pager.currentPage + it) % items.size }
    Column(
        Modifier.padding(end = 16.dp).width(340.dp).clip(RoundedCornerShape(20.dp)).background(colors.onBand.copy(alpha = 0.06f)).padding(vertical = 8.dp),
    ) {
        Text(
            stringResource(Res.string.showcase_others),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onBand.copy(alpha = 0.85f),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        next.forEach { page ->
            key(key(items[page])) {
                val other = slide(items[page])
                Row(
                    Modifier.clickable { scope.launch { pager.animateScrollToPage(page) } }.padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(if (other.wide) 86.dp else 48.dp, 48.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { other.cover(this) }
                    Column(Modifier.weight(1f)) {
                        Text(other.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.onBand, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        other.subtitle?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onBand.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
