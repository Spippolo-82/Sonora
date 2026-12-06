package io.ymusic.ui

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** Material 3 Expressive's morphing indicator, for a page or section still loading; small inline waits keep a spinner. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PageLoadingIndicator(modifier: Modifier = Modifier, color: Color = DesignColors.Accent) {
    LoadingIndicator(modifier, color = color)
}
