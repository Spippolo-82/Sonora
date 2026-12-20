package io.sonora.ui.widgets

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.launch

/** A label around an [IntroPage]'s shape: an icon and, when there is one, a word; [at] places it in the picture. */
internal class IntroPill(val icon: ImageVector, val label: String?, val at: BiasAlignment)

/** One page of an [IntroPager]: [icon] on an expressive [shape], [pills] around it, then [title] and [body]. */
internal class IntroPage(
    val shape: RoundedPolygon,
    val icon: ImageVector,
    val title: String,
    val body: String,
    val pills: List<IntroPill>,
)

/**
 * A short presentation swiped page by page: Skip at the top, the dots of the pages, and the main button at
 * the foot, Next until the last page, where [finishLabel] ends it. Skip and finish both call [onDone].
 */
@Composable
internal fun IntroPager(
    pages: List<IntroPage>,
    nextLabel: String,
    finishLabel: String,
    skipLabel: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == pages.lastIndex
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterEnd) {
                TextButton(onClick = onDone, enabled = !last, modifier = Modifier.alpha(if (last) 0f else 1f)) { Text(skipLabel) }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { index -> IntroPageContent(pages[index]) }
            IntroDots(pages.size, pager.currentPage)
            Button(
                onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).heightIn(min = 56.dp),
            ) {
                Text(if (last) finishLabel else nextLabel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun IntroPageContent(page: IntroPage) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.widthIn(max = 360.dp).fillMaxWidth().height(300.dp)) {
            Box(
                Modifier.align(Alignment.Center).size(minOf(maxWidth, 240.dp)).clip(page.shape.toShape()).background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(page.icon, null, Modifier.size(88.dp), tint = scheme.onPrimaryContainer)
            }
            page.pills.forEach { pill -> IntroPillChip(pill, Modifier.align(pill.at)) }
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.widthIn(max = 400.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                page.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(page.body, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun IntroPillChip(pill: IntroPill, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier.clearAndSetSemantics {}, shape = CircleShape, color = scheme.surfaceContainerLowest, shadowElevation = 2.dp) {
        if (pill.label == null) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(pill.icon, null, Modifier.size(22.dp), tint = scheme.primary) }
        } else {
            Row(
                Modifier.height(32.dp).padding(start = 10.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(pill.icon, null, Modifier.size(18.dp), tint = scheme.primary)
                Text(pill.label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
            }
        }
    }
}

@Composable
private fun IntroDots(count: Int, current: Int) {
    Row(Modifier.padding(vertical = 16.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) { index ->
            val active = index == current
            val width by animateDpAsState(if (active) 24.dp else 8.dp)
            Box(
                Modifier.size(width, 8.dp).clip(CircleShape)
                    .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}
