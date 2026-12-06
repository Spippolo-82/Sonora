package io.ymusic.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import com.materialkolor.blend.Blend
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.score.Score
import io.ymusic.imageloader.ImageLoader
import io.ymusic.player.Player
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** [AppSettings.theme] value of the Material You theme: M3 roles from one seed, light or dark with the system. */
const val MaterialYouTheme = "you"

/** Every Material 3 color role of [seed], by the tonal-spot scheme on HCT; the on-roles meet M3 contrast. */
fun materialScheme(seed: Color, dark: Boolean): ColorScheme {
    val s = SchemeTonalSpot(Hct.fromInt(seed.toArgb()), dark, 0.0)
    fun c(argb: Int) = Color(argb)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c(s.primary),
        onPrimary = c(s.onPrimary),
        primaryContainer = c(s.primaryContainer),
        onPrimaryContainer = c(s.onPrimaryContainer),
        inversePrimary = c(s.inversePrimary),
        secondary = c(s.secondary),
        onSecondary = c(s.onSecondary),
        secondaryContainer = c(s.secondaryContainer),
        onSecondaryContainer = c(s.onSecondaryContainer),
        tertiary = c(s.tertiary),
        onTertiary = c(s.onTertiary),
        tertiaryContainer = c(s.tertiaryContainer),
        onTertiaryContainer = c(s.onTertiaryContainer),
        background = c(s.background),
        onBackground = c(s.onBackground),
        surface = c(s.surface),
        onSurface = c(s.onSurface),
        surfaceVariant = c(s.surfaceVariant),
        onSurfaceVariant = c(s.onSurfaceVariant),
        surfaceTint = c(s.surfaceTint),
        inverseSurface = c(s.inverseSurface),
        inverseOnSurface = c(s.inverseOnSurface),
        error = c(s.error),
        onError = c(s.onError),
        errorContainer = c(s.errorContainer),
        onErrorContainer = c(s.onErrorContainer),
        outline = c(s.outline),
        outlineVariant = c(s.outlineVariant),
        scrim = c(s.scrim),
        surfaceBright = c(s.surfaceBright),
        surfaceDim = c(s.surfaceDim),
        surfaceContainerLowest = c(s.surfaceContainerLowest),
        surfaceContainerLow = c(s.surfaceContainerLow),
        surfaceContainer = c(s.surfaceContainer),
        surfaceContainerHigh = c(s.surfaceContainerHigh),
        surfaceContainerHighest = c(s.surfaceContainerHighest),
    )
}

/** The app's roles read from M3's: every screen keeps reading [DesignColors], and the M3 scheme rides along whole. */
fun materialPalette(seed: Color, dark: Boolean): DesignPalette {
    val m = materialScheme(seed, dark)
    return DesignPalette(
        isDark = dark,
        Accent = m.primary,
        InkStrong = m.onSurface,
        Ink = m.onSurface,
        InkMuted = lerp(m.onSurface, m.onSurfaceVariant, 0.5f),
        InkSoft = m.onSurfaceVariant,
        InkSecondary = m.onSurfaceVariant,
        InkFaint = m.outline,
        IconDots = m.outline,
        OnInk = m.surface,
        OnAccent = m.onPrimary,
        Placeholder = m.surfaceContainerHighest,
        PlaceholderDim = m.surfaceContainerHigh,
        PlaceholderIcon = m.outline,
        StackNear = m.surfaceContainerHighest,
        StackFar = m.surfaceContainerHigh,
        StackTab = m.surfaceContainerHigh,
        Outline = m.outline,
        OutlineSoft = m.outlineVariant,
        Divider = m.outlineVariant,
        DividerMini = m.outlineVariant,
        Surface = m.surface,
        SurfaceDim = m.surfaceContainerLow,
        SurfaceElevated = m.surfaceContainer,
        SettingsCard = m.surfaceContainerHigh,
        FieldPill = m.surfaceContainerHighest,
        BrandGreen = harmonized(Color(0xFF1DB954), m.primary),
        material = m,
    )
}

/** [color] at another HCT [tone], keeping its hue and chroma: the M3 way to lighten or darken without a hue drift. */
fun Color.atTone(tone: Double): Color {
    val hct = Hct.fromInt(toArgb())
    return Color(Hct.from(hct.hue, hct.chroma, tone).toInt())
}

/** [color]'s hue moved a little toward [toward]'s, as M3 harmonizes fixed colors with the theme. */
fun harmonized(color: Color, toward: Color): Color = Color(Blend.harmonize(color.toArgb(), toward.toArgb()))

/** [count] tints spread around [accent]'s hue in HCT, readable under white text in either theme. */
fun hueTints(accent: Color, count: Int): List<Color> {
    val hct = Hct.fromInt(accent.toArgb())
    return List(count) { i -> Color(Hct.from((hct.hue + i * 360.0 / count) % 360.0, maxOf(hct.chroma, 36.0), 40.0).toInt()) }
}

/** The dominant, most M3-suitable color of [pixels] (ARGB), or null for an image without one. */
fun seedOf(pixels: IntArray): Color? {
    if (pixels.isEmpty()) return null
    val quantized = QuantizerCelebi.quantize(pixels, 128)
    return Score.score(quantized, 1, null, false).firstOrNull()?.let { Color(it) }
}

/**
 * The seed of the playing song's cover, while [enabled]: null before the first cover or for an item without one,
 * and the last seed holds through a cover that yields none.
 */
@Composable
internal fun rememberArtworkSeed(player: Player, imageLoader: ImageLoader?, enabled: Boolean, log: Logger?): State<Color?> {
    val seeds = remember { LinkedHashMap<String, Color?>() }
    return produceState<Color?>(null, player, imageLoader, enabled) {
        if (!enabled || imageLoader == null) {
            value = null
            return@produceState
        }
        player.queue.map { it.currentItem?.displayThumbnailUrl }.distinctUntilChanged().collect { url ->
            if (url == null) return@collect
            val seed = if (url in seeds) {
                seeds[url]
            } else {
                try {
                    val bitmap = imageLoader.loadOrNull(url, SEED_IMAGE_PX, SEED_IMAGE_PX)
                    withContext(Dispatchers.Default) { bitmap?.toPixelMap()?.buffer?.let(::seedOf) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.log(Logger.Level.WARN, "artwork seed failed", e)
                    null
                }.also {
                    seeds[url] = it
                    if (seeds.size > SEED_CACHE) seeds.remove(seeds.keys.first())
                }
            }
            if (seed != null) value = seed
        }
    }
}

private const val SEED_IMAGE_PX = 112
private const val SEED_CACHE = 64

/** [target], reached from the palette shown before it in a short blend, so a new cover's colors flow in. */
@Composable
internal fun animatedPalette(target: DesignPalette): DesignPalette {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (target == to) return@LaunchedEffect
        from = if (progress.value >= 1f) to else lerpPalette(from, to, progress.value)
        to = target
        if (from.isDark != target.isDark || from.material == null || target.material == null) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(1f, tween(PALETTE_BLEND_MS))
    }
    // Stepped: each step recomposes the themed tree, so a handful of steps carries the blend.
    val step = (progress.value * PALETTE_BLEND_STEPS).toInt() / PALETTE_BLEND_STEPS.toFloat()
    return remember(from, to, step) { if (step >= 1f) to else lerpPalette(from, to, step) }
}

private const val PALETTE_BLEND_MS = 500
private const val PALETTE_BLEND_STEPS = 10

private fun lerpPalette(a: DesignPalette, b: DesignPalette, t: Float): DesignPalette {
    fun l(x: Color, y: Color) = lerp(x, y, t)
    val am = a.material
    val bm = b.material
    return DesignPalette(
        isDark = b.isDark,
        Accent = l(a.Accent, b.Accent),
        InkStrong = l(a.InkStrong, b.InkStrong),
        Ink = l(a.Ink, b.Ink),
        InkMuted = l(a.InkMuted, b.InkMuted),
        InkSoft = l(a.InkSoft, b.InkSoft),
        InkSecondary = l(a.InkSecondary, b.InkSecondary),
        InkFaint = l(a.InkFaint, b.InkFaint),
        IconDots = l(a.IconDots, b.IconDots),
        OnInk = l(a.OnInk, b.OnInk),
        OnAccent = l(a.OnAccent, b.OnAccent),
        Placeholder = l(a.Placeholder, b.Placeholder),
        PlaceholderDim = l(a.PlaceholderDim, b.PlaceholderDim),
        PlaceholderIcon = l(a.PlaceholderIcon, b.PlaceholderIcon),
        StackNear = l(a.StackNear, b.StackNear),
        StackFar = l(a.StackFar, b.StackFar),
        StackTab = l(a.StackTab, b.StackTab),
        Outline = l(a.Outline, b.Outline),
        OutlineSoft = l(a.OutlineSoft, b.OutlineSoft),
        Divider = l(a.Divider, b.Divider),
        DividerMini = l(a.DividerMini, b.DividerMini),
        Surface = l(a.Surface, b.Surface),
        SurfaceDim = l(a.SurfaceDim, b.SurfaceDim),
        SurfaceElevated = l(a.SurfaceElevated, b.SurfaceElevated),
        SettingsCard = l(a.SettingsCard, b.SettingsCard),
        FieldPill = l(a.FieldPill, b.FieldPill),
        BrandGreen = l(a.BrandGreen, b.BrandGreen),
        material = if (am != null && bm != null) lerpScheme(am, bm, t) else bm,
    )
}

private fun lerpScheme(a: ColorScheme, b: ColorScheme, t: Float): ColorScheme {
    fun l(x: Color, y: Color) = lerp(x, y, t)
    return b.copy(
        primary = l(a.primary, b.primary),
        onPrimary = l(a.onPrimary, b.onPrimary),
        primaryContainer = l(a.primaryContainer, b.primaryContainer),
        onPrimaryContainer = l(a.onPrimaryContainer, b.onPrimaryContainer),
        inversePrimary = l(a.inversePrimary, b.inversePrimary),
        secondary = l(a.secondary, b.secondary),
        onSecondary = l(a.onSecondary, b.onSecondary),
        secondaryContainer = l(a.secondaryContainer, b.secondaryContainer),
        onSecondaryContainer = l(a.onSecondaryContainer, b.onSecondaryContainer),
        tertiary = l(a.tertiary, b.tertiary),
        onTertiary = l(a.onTertiary, b.onTertiary),
        tertiaryContainer = l(a.tertiaryContainer, b.tertiaryContainer),
        onTertiaryContainer = l(a.onTertiaryContainer, b.onTertiaryContainer),
        background = l(a.background, b.background),
        onBackground = l(a.onBackground, b.onBackground),
        surface = l(a.surface, b.surface),
        onSurface = l(a.onSurface, b.onSurface),
        surfaceVariant = l(a.surfaceVariant, b.surfaceVariant),
        onSurfaceVariant = l(a.onSurfaceVariant, b.onSurfaceVariant),
        surfaceTint = l(a.surfaceTint, b.surfaceTint),
        inverseSurface = l(a.inverseSurface, b.inverseSurface),
        inverseOnSurface = l(a.inverseOnSurface, b.inverseOnSurface),
        outline = l(a.outline, b.outline),
        outlineVariant = l(a.outlineVariant, b.outlineVariant),
        surfaceBright = l(a.surfaceBright, b.surfaceBright),
        surfaceDim = l(a.surfaceDim, b.surfaceDim),
        surfaceContainerLowest = l(a.surfaceContainerLowest, b.surfaceContainerLowest),
        surfaceContainerLow = l(a.surfaceContainerLow, b.surfaceContainerLow),
        surfaceContainer = l(a.surfaceContainer, b.surfaceContainer),
        surfaceContainerHigh = l(a.surfaceContainerHigh, b.surfaceContainerHigh),
        surfaceContainerHighest = l(a.surfaceContainerHighest, b.surfaceContainerHighest),
    )
}
