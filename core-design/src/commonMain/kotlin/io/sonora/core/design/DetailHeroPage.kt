package io.sonora.core.design

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape

/**
 * The head of a feature's detail page (a podcast), drawn as the app's album and playlist pages: the cover's colors
 * from [art], the [facts] pill, Play and Shuffle (dimmed when null), then [actions] as round buttons at the row's end.
 */
class DetailHeroPage(
    val title: String,
    val subtitle: String?,
    val facts: List<ShowcaseFact>,
    val art: String?,
    val onPlay: (() -> Unit)?,
    val onShuffle: (() -> Unit)?,
    val actions: List<ShowcaseButton> = emptyList(),
    val cover: @Composable BoxScope.(Shape) -> Unit,
)
