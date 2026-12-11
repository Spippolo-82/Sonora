package io.ymusic.ui

import androidx.compose.ui.graphics.ImageBitmap

internal actual val blursStill: Boolean = false

internal actual fun stillBlur(bitmap: ImageBitmap, sigmaPx: Float): ImageBitmap? = null
