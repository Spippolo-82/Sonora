package io.ymusic.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ShowcaseFact
import io.sonora.core.design.ShowcaseFactKind
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.n_songs
import org.jetbrains.compose.resources.pluralStringResource

private val FACTS_PILL_HEIGHT = 30.dp
private val FACTS_PILL_TOP = 10.dp
internal val FACTS_PILL_SPACE = FACTS_PILL_HEIGHT + FACTS_PILL_TOP
private val BUTTON_SIZE = 48.dp

private fun ShowcaseFactKind.icon(): ImageVector? = when (this) {
    ShowcaseFactKind.Plain -> null
    ShowcaseFactKind.Author -> Symbols.Outlined.Person
    ShowcaseFactKind.Tracks -> Symbols.Outlined.MusicNote
    ShowcaseFactKind.Duration -> Symbols.Outlined.Schedule
    ShowcaseFactKind.Date -> Symbols.Outlined.NewReleases
    ShowcaseFactKind.Views -> Symbols.Outlined.Visibility
    ShowcaseFactKind.Progress -> Symbols.Outlined.History
}

/** An album's pill: its year, how many songs, how long. */
@Composable
internal fun albumFacts(year: Int?, songCount: Int, durationMs: Long?): List<ShowcaseFact> = listOfNotNull(
    year?.let { ShowcaseFact(it.toString()) },
    songCount.takeIf { it > 0 }?.let { ShowcaseFact(pluralStringResource(Res.plurals.n_songs, it, it), ShowcaseFactKind.Tracks) },
    ShowcaseFact.duration(durationMs),
)

/** The facts side by side in one tonal pill, each with its icon, thin rules between them; read out as one line. */
@Composable
internal fun ShowcaseFactsPill(facts: List<ShowcaseFact>, ink: Color) {
    if (facts.isEmpty()) return
    Row(
        Modifier.padding(top = FACTS_PILL_TOP).height(FACTS_PILL_HEIGHT)
            .clip(CircleShape).background(ink.copy(alpha = 0.12f))
            .clearAndSetSemantics { text = AnnotatedString(facts.joinToString(" · ") { it.text }) }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        facts.forEachIndexed { index, fact ->
            if (index > 0) Box(Modifier.width(1.dp).height(14.dp).background(ink.copy(alpha = 0.3f)))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                fact.kind.icon()?.let { Icon(it, null, Modifier.size(15.dp), tint = ink) }
                Text(fact.text, color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShowcasePrimaryButton(action: ShowcaseAction, colors: ShowcaseColors, enabled: Boolean, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = expressivePressShape(interaction, rest = BUTTON_SIZE / 2, pressed = 12.dp)
    Row(
        modifier.height(BUTTON_SIZE).clip(shape).background(colors.accent)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                onClick = action.onClick,
                onLongClick = action.onLongClick,
            )
            .padding(start = 18.dp, end = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(action.icon, null, Modifier.size(22.dp), tint = colors.onAccent)
        Text(action.label, color = colors.onAccent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A round tonal button: the icon alone, its label read out. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShowcaseIconButton(action: ShowcaseAction, colors: ShowcaseColors, enabled: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val shape = expressivePressShape(interaction, rest = BUTTON_SIZE / 2, pressed = 12.dp)
    Box(
        Modifier.size(BUTTON_SIZE).clip(shape).background(colors.onBand.copy(alpha = 0.12f))
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                onClick = action.onClick,
                onLongClick = action.onLongClick,
            )
            .semantics {
                contentDescription = action.label
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(action.icon, null, Modifier.size(22.dp), tint = colors.onBand)
    }
}

@Composable
internal fun ShowcaseHeart(favorite: ShowcaseFavorite, colors: ShowcaseColors) {
    Box(Modifier.size(BUTTON_SIZE).clip(CircleShape).background(colors.onBand.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        AnimatedHeart(favorite.liked, favorite.onToggle, iconSize = 22.dp, hitSize = BUTTON_SIZE, offTint = colors.onBand)
    }
}

/** Which page is shown: the current one a longer dash in the accent. */
@Composable
internal fun ShowcaseDots(count: Int, current: Int, colors: ShowcaseColors) {
    if (count < 2) {
        Box(Modifier.height(16.dp))
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(count) { index ->
            val active = index == current
            val width by animateDpAsState(if (active) 18.dp else 6.dp)
            Box(
                Modifier.padding(horizontal = 3.dp).size(width, 6.dp).clip(CircleShape)
                    .background(if (active) colors.accent else colors.onBand.copy(alpha = 0.3f)),
            )
        }
    }
}
