package io.ymusic.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** One of a palette's accents, with the color of text on it. */
data class PresetAccent(val name: String, val color: Color, val onColor: Color)

/**
 * A named palette (the themes Rufin ships, after their upstream projects). [ground] is the page, [bar] the app bar
 * and rail, [card] the raised surfaces; [accents]' first is the default.
 */
data class ThemePreset(
    val id: String,
    val name: String,
    val dark: Boolean,
    val ground: Color,
    val ink: Color,
    val bar: Color,
    val card: Color,
    val accents: List<PresetAccent>,
) {
    val key: String get() = PRESET_PREFIX + id

    fun accent(hex: String): PresetAccent = accents.firstOrNull { accentHexOf(it.color) == hex } ?: accents.first()

    fun palette(accentHex: String): DesignPalette {
        val accent = accent(accentHex)
        fun ink(share: Float) = lerp(ground, ink, share)
        return DesignPalette(
            isDark = dark,
            Accent = accent.color,
            InkStrong = ink,
            Ink = ink(0.94f),
            InkMuted = ink(0.8f),
            InkSoft = ink(0.72f),
            InkSecondary = ink(0.6f),
            InkFaint = ink(0.47f),
            IconDots = ink(0.56f),
            OnInk = ground,
            OnAccent = accent.onColor,
            Placeholder = ink(0.13f),
            PlaceholderDim = ink(0.11f),
            PlaceholderIcon = ink(0.4f),
            StackNear = ink(0.13f),
            StackFar = ink(0.09f),
            StackTab = ink(0.11f),
            Outline = ink(0.3f),
            OutlineSoft = ink(0.23f),
            Divider = if (dark) lerp(ground, Color.Black, 0.2f) else ink(0.1f),
            DividerMini = if (dark) lerp(ground, Color.Black, 0.16f) else ink(0.12f),
            Surface = ground,
            SurfaceDim = lerp(ground, card, 0.5f),
            SurfaceElevated = bar,
            SettingsCard = card,
            FieldPill = lerp(card, ink, 0.07f),
            BrandGreen = Color(0xFF1DB954),
        )
    }
}

const val PRESET_PREFIX = "preset:"

fun themePresetOf(theme: String): ThemePreset? =
    theme.takeIf { it.startsWith(PRESET_PREFIX) }?.removePrefix(PRESET_PREFIX)?.let { id -> ThemePresets.firstOrNull { it.id == id } }

private fun rgb(hex: Long) = Color(0xFF000000 or hex)

private fun catppuccin(id: String, name: String, dark: Boolean, ground: Long, ink: Long, bar: Long, card: Long, on: Long, colors: List<Long>): ThemePreset {
    val names = listOf("Mauve", "Rosewater", "Flamingo", "Pink", "Red", "Maroon", "Peach", "Yellow", "Green", "Teal", "Sky", "Sapphire", "Blue", "Lavender")
    val whiteOn = setOf("Mauve", "Red", "Blue")
    return ThemePreset(
        id, name, dark, rgb(ground), rgb(ink), rgb(bar), rgb(card),
        names.zip(colors).map { (n, c) -> PresetAccent(n, rgb(c), if (!dark && n in whiteOn) Color.White else rgb(on)) },
    )
}

private fun single(id: String, name: String, dark: Boolean, ground: Long, ink: Long, bar: Long, card: Long, accent: Long, on: Long) =
    ThemePreset(id, name, dark, rgb(ground), rgb(ink), rgb(bar), rgb(card), listOf(PresetAccent(name, rgb(accent), rgb(on))))

val ThemePresets: List<ThemePreset> = listOf(
    catppuccin(
        "catppuccin-latte", "Catppuccin Latte", false, 0xEFF1F5, 0x4C4F69, 0xE6E9EF, 0xDCE0E8, 0x1D1D20,
        listOf(0x8839EF, 0xDC8A78, 0xDD7878, 0xEA76CB, 0xD20F39, 0xE64553, 0xFE640B, 0xDF8E1D, 0x40A02B, 0x179299, 0x04A5E5, 0x209FB5, 0x1E66F5, 0x7287FD),
    ),
    catppuccin(
        "catppuccin-frappe", "Catppuccin Frappé", true, 0x303446, 0xC6D0F5, 0x292C3C, 0x414559, 0x303446,
        listOf(0xCA9EE6, 0xF2D5CF, 0xEEBEBE, 0xF4B8E4, 0xE78284, 0xEA999C, 0xEF9F76, 0xE5C890, 0xA6D189, 0x81C8BE, 0x99D1DB, 0x85C1DC, 0x8CAAEE, 0xBABBF1),
    ),
    catppuccin(
        "catppuccin-macchiato", "Catppuccin Macchiato", true, 0x24273A, 0xCAD3F5, 0x1E2030, 0x363A4F, 0x24273A,
        listOf(0xC6A0F6, 0xF4DBD6, 0xF0C6C6, 0xF5BDE6, 0xED8796, 0xEE99A0, 0xF5A97F, 0xEED49F, 0xA6DA95, 0x8BD5CA, 0x91D7E3, 0x7DC4E4, 0x8AADF4, 0xB7BDF8),
    ),
    catppuccin(
        "catppuccin-mocha", "Catppuccin Mocha", true, 0x1E1E2E, 0xCDD6F4, 0x181825, 0x313244, 0x1E1E2E,
        listOf(0xCBA6F7, 0xF5E0DC, 0xF2CDCD, 0xF5C2E7, 0xF38BA8, 0xEBA0AC, 0xFAB387, 0xF9E2AF, 0xA6E3A1, 0x94E2D5, 0x89DCEB, 0x74C7EC, 0x89B4FA, 0xB4BEFE),
    ),
    single("dracula", "Dracula", true, 0x282A36, 0xF8F8F2, 0x1E1F29, 0x44475A, 0xBD93F9, 0x282A36),
    single("nord", "Nord", true, 0x2E3440, 0xECEFF4, 0x252936, 0x3B4252, 0x88C0D0, 0x2E3440),
    single("gruvbox", "Gruvbox", true, 0x282828, 0xEBDBB2, 0x1D2021, 0x32302F, 0xFABD2F, 0x282828),
    single("tokyo-night", "Tokyo Night", true, 0x1A1B26, 0xC0CAF5, 0x14151E, 0x232433, 0x7DCFFF, 0x1A1B26),
    single("solarized", "Solarized", true, 0x002B36, 0xEEE8D5, 0x073642, 0x0E414E, 0x268BD2, 0xFFFFFF),
    single("everforest", "Everforest", true, 0x232A2E, 0xD3C6AA, 0x1E2326, 0x343F38, 0xA7C080, 0x232A2E),
    single("rose-pine", "Rosé Pine", true, 0x191724, 0xE0DEF4, 0x16141F, 0x26233A, 0xEBBCBA, 0x191724),
    single("one-dark", "One Dark", true, 0x282C34, 0xABB2BF, 0x1E2128, 0x373B46, 0x61AFEF, 0x282C34),
    single("high-contrast-light", "High contrast light", false, 0xFFFFFF, 0x000000, 0xF0F0F0, 0xEEEEEE, 0x0033CC, 0xFFFFFF),
    single("high-contrast-dark", "High contrast dark", true, 0x000000, 0xFFFFFF, 0x101010, 0x1C1C1C, 0xFFD000, 0x000000),
)
