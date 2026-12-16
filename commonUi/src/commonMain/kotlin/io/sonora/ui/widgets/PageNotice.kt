package io.sonora.ui.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** A button under a [PageNotice]. */
internal class PageNoticeAction(val label: String, val icon: ImageVector? = null, val onClick: () -> Unit)

/**
 * A page with nothing to show (failed, empty): an icon in a tonal circle, what happened, the detail
 * (a category or `E` code, or why), then [secondary] as a tonal button and [primary] filled beside it, and
 * [tertiary], a way elsewhere, as a text button under them. The page-sized sibling of [ShelfNotice].
 */
@Composable
internal fun PageNotice(
    icon: ImageVector,
    title: String,
    detail: String? = null,
    modifier: Modifier = Modifier,
    secondary: PageNoticeAction? = null,
    primary: PageNoticeAction? = null,
    tertiary: PageNoticeAction? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(shape = CircleShape, color = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer) {
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(32.dp)) }
            }
            Spacer(Modifier.size(8.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            if (secondary != null || primary != null) {
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (secondary != null) {
                        FilledTonalButton(onClick = secondary.onClick) { PageNoticeLabel(secondary) }
                    }
                    if (primary != null) {
                        Button(onClick = primary.onClick) { PageNoticeLabel(primary) }
                    }
                }
            }
            if (tertiary != null) TextButton(onClick = tertiary.onClick) { PageNoticeLabel(tertiary) }
        }
    }
}

@Composable
private fun PageNoticeLabel(action: PageNoticeAction) {
    if (action.icon != null) {
        Icon(action.icon, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
    }
    Text(action.label)
}
