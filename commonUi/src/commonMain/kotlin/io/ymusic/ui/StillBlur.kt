package io.ymusic.ui

import androidx.compose.ui.graphics.ImageBitmap

/** Backdrops blur their picture once ([stillBlur]) rather than live on every frame. */
internal expect val blursStill: Boolean

/**
 * [bitmap] blurred once with a Gaussian of [sigmaPx] (in its own pixels), where a live blur redoes the work on every
 * frame (desktop draws in software on Linux); null where the live blur is cheap.
 */
internal expect fun stillBlur(bitmap: ImageBitmap, sigmaPx: Float): ImageBitmap?
