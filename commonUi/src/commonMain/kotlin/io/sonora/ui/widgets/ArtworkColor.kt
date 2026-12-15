package io.sonora.ui.widgets

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import io.ymusic.ui.LocalImageLoader
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.ymusic_logo_square
import io.ymusic.ui.seedOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource

private const val SEED_PX = 112

/** The seed color of the picture at [url], as the theme takes one from a cover; null until loaded or without one. */
@Composable
internal fun rememberSeedOf(url: String?): Color? {
    val loader = LocalImageLoader.current
    return produceState<Color?>(null, url, loader) {
        if (url == null || loader == null) return@produceState
        val bitmap = loader.loadOrNull(url, SEED_PX, SEED_PX)
        value = withContext(Dispatchers.Default) { bitmap?.toPixelMap()?.buffer?.let(::seedOf) }
    }.value
}

@Composable
internal fun AppLogoMark(modifier: Modifier) {
    Image(painterResource(Res.drawable.ymusic_logo_square), contentDescription = null, modifier = modifier.clip(CircleShape))
}
