package io.ymusic.imageloader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import okio.FileSystem
import okio.Path
import okio.Sink
import okio.buffer
import kotlin.math.roundToInt

// inSampleSize decodes at 1/2^n directly — the full-size bitmap is never allocated. The result is
// the smallest power-of-two subsample still covering (or, [fit], still reaching) the target — up to
// 2x the request — the platform's standard efficient-decode recipe.
internal actual fun decodeScaled(bytes: ByteArray, maxWidth: Int, maxHeight: Int, fit: Boolean): DecodedImage {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        throw IllegalArgumentException("undecodable image (${bytes.size} bytes)")
    }
    val sample = sampleSize(bounds.outWidth, bounds.outHeight, maxWidth, maxHeight, fit)
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        ?: throw IllegalArgumentException("undecodable image (${bytes.size} bytes)")
    return DecodedImage(bitmap.scaledTo(maxWidth, maxHeight, fit).asImageBitmap(), bounds.outWidth, bounds.outHeight)
}

internal actual fun decodeScaledFile(
    fileSystem: FileSystem,
    path: Path,
    maxWidth: Int,
    maxHeight: Int,
    fit: Boolean,
): DecodedImage {
    if (fileSystem !== FileSystem.SYSTEM) {
        // Test fakes have no real files for BitmapFactory — read through the fake instead.
        return decodeScaled(fileSystem.read(path) { readByteArray() }, maxWidth, maxHeight, fit)
    }
    val file = path.toString()
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        throw IllegalArgumentException("undecodable image file: $path")
    }
    val sample = sampleSize(bounds.outWidth, bounds.outHeight, maxWidth, maxHeight, fit)
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = BitmapFactory.decodeFile(file, options)
        ?: throw IllegalArgumentException("undecodable image file: $path")
    return DecodedImage(bitmap.scaledTo(maxWidth, maxHeight, fit).asImageBitmap(), bounds.outWidth, bounds.outHeight)
}

/**
 * The subsampled decode drawn down to cover (or fit) the box exactly, as the Skia decoders do: a power-of-two
 * sample alone can leave up to 2x per side, 4x the bytes in the memory cache. Software ARGB_8888 on purpose:
 * cover colors, share cards and the WebP disk cache read pixels, which a HARDWARE bitmap refuses.
 */
private fun Bitmap.scaledTo(maxWidth: Int, maxHeight: Int, fit: Boolean): Bitmap {
    if (maxWidth <= 0 || maxHeight <= 0) return this
    val sx = maxWidth.toFloat() / width
    val sy = maxHeight.toFloat() / height
    val scale = if (fit) minOf(sx, sy) else maxOf(sx, sy)
    if (scale >= EXACT_SCALE_MIN_GAIN) return this
    val w = (width * scale).roundToInt().coerceAtLeast(1)
    val h = (height * scale).roundToInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(this, w, h, true)
    if (scaled !== this) recycle()
    return scaled
}

/** Below this share of the sampled size a draw-down pays for itself; above it the saving is too small. */
private const val EXACT_SCALE_MIN_GAIN = 0.8f

/** Halving keeps covering while both sides stay >= the box; keeps fitting while either does. */
private fun sampleSize(width: Int, height: Int, maxWidth: Int, maxHeight: Int, fit: Boolean): Int {
    var sample = 1
    while (true) {
        val w = width / (sample * 2)
        val h = height / (sample * 2)
        val keeps = if (fit) w >= maxWidth || h >= maxHeight else w >= maxWidth && h >= maxHeight
        if (!keeps) return sample
        sample *= 2
    }
}

internal actual fun encodeWebpToSink(bitmap: ImageBitmap, sink: Sink) {
    val buffered = sink.buffer()
    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Bitmap.CompressFormat.WEBP_LOSSY
    } else {
        @Suppress("DEPRECATION") // lossy at quality < 100 — the pre-R spelling of WEBP_LOSSY
        Bitmap.CompressFormat.WEBP
    }
    bitmap.asAndroidBitmap().compress(format, SCALED_WEBP_QUALITY, buffered.outputStream())
    buffered.emit()
}
