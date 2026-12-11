package io.ymusic.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.math.roundToInt

internal actual val blursStill: Boolean = true

internal actual fun stillBlur(bitmap: ImageBitmap, sigmaPx: Float): ImageBitmap? {
    val image = Image.makeFromBitmap(bitmap.asSkiaBitmap())
    // A blur this wide loses nothing at a quarter of the size, and the work shrinks sixteenfold.
    val scale = (STILL_BLUR_EDGE / maxOf(image.width, image.height).toFloat()).coerceAtMost(1f)
    val width = (image.width * scale).roundToInt().coerceAtLeast(1)
    val height = (image.height * scale).roundToInt().coerceAtLeast(1)
    val surface = Surface.makeRasterN32Premul(width, height)
    val sigma = (sigmaPx * scale).coerceAtLeast(0.5f)
    Paint().use { paint ->
        paint.imageFilter = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
        surface.canvas.drawImageRect(image, Rect.makeWH(width.toFloat(), height.toFloat()), paint)
    }
    return surface.makeImageSnapshot().toComposeImageBitmap().also {
        surface.close()
        image.close()
    }
}

private const val STILL_BLUR_EDGE = 160f
