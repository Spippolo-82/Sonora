package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.ymusic.ui.icons.Symbols

/** Which marks the covers of a grid carry, as the user set them in Personalization. */
@Immutable
internal data class CoverBadges(val favorite: Boolean = true, val rating: Boolean = true)

internal val LocalCoverBadges = compositionLocalOf { CoverBadges() }

internal const val COVER_FAVORITE_BADGE_KEY = "covers.favorite_badge"
internal const val COVER_RATING_STARS_KEY = "covers.rating_stars"

private val Scrim = Color.Black.copy(alpha = 0.55f)
private val Gold = Color(0xFFFFC94D)

/** A heart at the cover's top end when [starred], and its [rating] in stars along the bottom. */
@Composable
internal fun BoxScope.CoverBadgeMarks(starred: Boolean, rating: Int?) {
    val shown = LocalCoverBadges.current
    if (shown.favorite && starred) {
        Icon(
            Symbols.Filled.Favorite,
            null,
            tint = Color(0xFFFF5A6E),
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).background(Scrim, CircleShape).padding(4.dp).size(14.dp),
        )
    }
    if (shown.rating && rating != null && rating > 0) {
        Row(Modifier.align(Alignment.BottomStart).padding(6.dp).background(Scrim, RoundedCornerShape(8.dp)).padding(horizontal = 4.dp, vertical = 2.dp)) {
            repeat(5) { index ->
                Icon(Symbols.Filled.Star, null, tint = if (index < rating) Gold else Color.White.copy(alpha = 0.35f), modifier = Modifier.size(11.dp))
            }
        }
    }
}
