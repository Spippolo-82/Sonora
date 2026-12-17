package io.sonora.ui.widgets

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import io.sonora.ui.art.ArtSeeds
import io.ymusic.ui.LocalImageLoader
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.ymusic_logo_square
import org.jetbrains.compose.resources.painterResource

/** The seed color of the picture at [url], as the theme takes one from a cover; null until loaded or without one. */
@Composable
internal fun rememberSeedOf(url: String?): Color? {
    val loader = LocalImageLoader.current
    return produceState(url?.let(ArtSeeds::cached), url, loader) {
        if (url == null || loader == null) return@produceState
        value = ArtSeeds.of(loader, url)
    }.value
}

@Composable
internal fun AppLogoMark(modifier: Modifier) {
    Image(painterResource(Res.drawable.ymusic_logo_square), contentDescription = null, modifier = modifier.clip(CircleShape))
}
