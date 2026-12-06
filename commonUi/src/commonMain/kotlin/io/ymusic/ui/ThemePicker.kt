package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.settings_accent_color
import io.ymusic.ui.resources.settings_theme
import io.ymusic.ui.resources.settings_theme_amoled
import io.ymusic.ui.resources.settings_theme_basic
import io.ymusic.ui.resources.settings_theme_dark
import io.ymusic.ui.resources.settings_theme_high_contrast_dark
import io.ymusic.ui.resources.settings_theme_high_contrast_light
import io.ymusic.ui.resources.settings_theme_light
import io.ymusic.ui.resources.settings_theme_palettes
import io.ymusic.ui.resources.settings_theme_system
import io.ymusic.ui.resources.settings_theme_you
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** "" = follow system, per [AppSettings.theme]. */
private val BasicThemes: List<Pair<String, StringResource>> = listOf(
    "" to Res.string.settings_theme_system,
    "light" to Res.string.settings_theme_light,
    "dark" to Res.string.settings_theme_dark,
    "amoled" to Res.string.settings_theme_amoled,
    MaterialYouTheme to Res.string.settings_theme_you,
)

@Composable
private fun themeName(theme: String): String {
    BasicThemes.firstOrNull { it.first == theme }?.let { return stringResource(it.second) }
    val preset = themePresetOf(theme) ?: return stringResource(Res.string.settings_theme_system)
    return when (preset.id) {
        "high-contrast-light" -> stringResource(Res.string.settings_theme_high_contrast_light)
        "high-contrast-dark" -> stringResource(Res.string.settings_theme_high_contrast_dark)
        else -> preset.name
    }
}

@Composable
internal fun ThemeRow(current: String, accentHex: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingsValueRow(stringResource(Res.string.settings_theme), themeName(current)) { open = true }
    if (open) {
        ThemePickerSheet(current, accentHex, onDismiss = { open = false }, onSelect = { onSelect(it); open = false })
    }
}

/** A named palette's own accents, as swatches; nothing for a palette with one. */
@Composable
internal fun PresetAccentRow(preset: ThemePreset, currentHex: String, onPick: (String) -> Unit) {
    if (preset.accents.size < 2) return
    val selected = preset.accent(currentHex)
    Column(Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical)) {
        Text(stringResource(Res.string.settings_accent_color), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
        Spacer(Modifier.height(DesignSpacing.Space8))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            preset.accents.forEach { accent ->
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(accent.color)
                        .clickable { onPick(if (accent == preset.accents.first()) "" else accentHexOf(accent.color)) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (accent == selected) Icon(Icons.Default.Check, accent.name, tint = accent.onColor, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsValueRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink), modifier = Modifier.weight(1f))
        Text(value, style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary))
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ThemePickerSheet(current: String, accentHex: String, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val systemDark = isSystemInDarkTheme()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = DesignSpacing.Space16),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
        ) {
            Text(
                stringResource(Res.string.settings_theme),
                style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.InkStrong),
                modifier = Modifier.padding(bottom = DesignSpacing.Space8),
            )
            ThemeGroupTitle(stringResource(Res.string.settings_theme_basic))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BasicThemes.forEach { (value, _) ->
                    ThemeTile(themeName(value), designPaletteFor(value, systemDark, accentHex), selected = value == current) { onSelect(value) }
                }
            }
            Spacer(Modifier.height(DesignSpacing.Space8))
            ThemeGroupTitle(stringResource(Res.string.settings_theme_palettes))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ThemePresets.forEach { preset ->
                    ThemeTile(themeName(preset.key), remember(preset) { preset.palette("") }, selected = preset.key == current) { onSelect(preset.key) }
                }
            }
        }
    }
}

@Composable
private fun ThemeGroupTitle(text: String) {
    Text(text, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Accent))
}

/** A miniature of the app in [palette]: bar, a card with two lines of text and the accent's play pill. */
@Composable
private fun ThemeTile(name: String, palette: DesignPalette, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.width(112.dp).clip(shape).clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().height(76.dp).clip(shape).background(palette.Surface)
                .border(if (selected) 2.dp else 1.dp, if (selected) DesignColors.Accent else DesignColors.OutlineSoft, shape),
        ) {
            Box(Modifier.fillMaxWidth().height(14.dp).background(palette.SurfaceElevated))
            Column(
                Modifier.padding(start = 8.dp, top = 22.dp, end = 8.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(palette.SettingsCard).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.width(52.dp).height(5.dp).clip(CircleShape).background(palette.InkStrong))
                Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(palette.InkSecondary))
                Box(Modifier.width(30.dp).height(9.dp).clip(CircleShape).background(palette.Accent))
            }
            if (selected) {
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(16.dp).clip(CircleShape).background(DesignColors.Accent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Check, null, tint = DesignColors.OnAccent, modifier = Modifier.size(12.dp))
                }
            }
        }
        Text(
            name,
            style = TextStyle(fontSize = 12.sp, lineHeight = 14.sp, color = DesignColors.Ink),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp),
        )
    }
}
