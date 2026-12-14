package io.sonora.ui.nowplaying

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.Player
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.AppDropdownMenu
import io.ymusic.ui.AppGraph
import io.ymusic.ui.CaptionOverlay
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.HoldVideoOverlay
import io.ymusic.ui.VideoHole
import io.ymusic.ui.captionTwoRowHeight
import io.ymusic.ui.displayName
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.inRecentCaptionLanguages
import io.ymusic.ui.recordRecentCaptionLanguage
import io.ymusic.ui.rememberCaptionLook
import io.ymusic.ui.rememberRecentCaptionLanguages
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.captions_auto_translate
import io.ymusic.ui.resources.captions_off
import io.ymusic.ui.resources.cd_captions
import io.ymusic.ui.showsAudioOnly
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Captions centered on the picture (the video's contain-fit rect, as [VideoHole] lays it out): in the bar
 * below it when that bar fits two rows clear of the controls strip, otherwise over the picture's bottom.
 */
@Composable
internal fun BoxScope.PlayerCaptionOverlay(
    graph: AppGraph,
    player: io.ymusic.player.Player,
    overlayVisible: Boolean,
    fill: Boolean = false,
    controlsStrip: Dp? = null,
) {
    val lines by player.captionLines.collectAsStateWithLifecycle()
    if (lines.isEmpty()) return
    val status by player.status.collectAsStateWithLifecycle()
    val audioOnly = showsAudioOnly(player)
    val strip = controlsStrip ?: (VideoControlsStrip * LocalVideoOverlayScale.current)
    val controlsInset by animateDpAsState(if (overlayVisible) strip else 12.dp)
    val look = rememberCaptionLook(graph)
    val twoRows = captionTwoRowHeight(look.scale)
    BoxWithConstraints(Modifier.matchParentSize()) {
        val ratio = status.videoSize?.aspectRatio?.takeIf { it > 0f } ?: (16f / 9f)
        val pictureWidth: Dp
        val pictureHeight: Dp
        if (fill || audioOnly || maxWidth / maxHeight <= ratio) {
            pictureWidth = maxWidth
            pictureHeight = if (fill || audioOnly) maxHeight else maxWidth / ratio
        } else {
            pictureWidth = maxHeight * ratio
            pictureHeight = maxHeight
        }
        val bar = (maxHeight - pictureHeight) / 2
        if (bar >= twoRows + strip + DesignSpacing.Space8) {
            CaptionOverlay(
                lines,
                look,
                Modifier.align(Alignment.TopCenter)
                    .padding(top = bar + pictureHeight + DesignSpacing.Space8)
                    .width(pictureWidth),
            )
        } else {
            CaptionOverlay(
                lines,
                look,
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = maxOf(bar + 12.dp, controlsInset))
                    .width(pictureWidth),
            )
        }
    }
}

/**
 * The video CC control: hidden when the source has no caption tracks. Tapping opens a menu of
 * Off + every available language (checkmark on the active one); the glyph is accent-filled while
 * captions are on. Picking a language turns captions on and selects it; Off hides them.
 */
@Composable
internal fun CaptionToggle(
    player: io.ymusic.player.Player,
    settings: SettingsStore,
    offTint: Color,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
) {
    val captions by player.captions.collectAsStateWithLifecycle()
    val config by player.config.collectAsStateWithLifecycle()
    val recentLanguages = rememberRecentCaptionLanguages(settings)
    val scope = rememberCoroutineScope()
    if (captions.tracks.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    var translateOpen by remember { mutableStateOf(false) }
    HoldVideoOverlay(open || translateOpen)
    val (translations, tracks) = captions.tracks.partition { it.kind == AUTO_TRANSLATE_KIND }
    fun isOn(track: io.ymusic.player.CaptionTrack) = config.captionVisible &&
        (track.id == captions.selectedLanguage || track.languageCode == captions.selectedLanguage)
    fun pick(track: io.ymusic.player.CaptionTrack) {
        player.selectCaption(track.id)
        player.setCaptionVisible(true)
        open = false
        translateOpen = false
        scope.launch { settings.recordRecentCaptionLanguage(track.languageCode) }
    }
    val onTrack = tracks.firstOrNull { isOn(it) } ?: translations.firstOrNull { isOn(it) }
    val captionState = onTrack?.displayName ?: stringResource(Res.string.captions_off)
    Box {
        ActionIcon(
            if (config.captionVisible) Symbols.Default.ClosedCaption else Symbols.Outlined.ClosedCaptionOff,
            "${stringResource(Res.string.cd_captions)}, $captionState",
            iconSize = iconSize,
            hitSize = hitSize,
            tint = if (config.captionVisible) DesignColors.Accent else offTint,
            onClick = { open = true },
        )
        if (open) {
            AppDropdownMenu(expanded = true, onDismissRequest = { open = false }) {
                val off = !config.captionVisible
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.captions_off)) },
                    onClick = { player.setCaptionVisible(false); open = false },
                    modifier = Modifier.menuChoice(off),
                    trailingIcon = selectedCheck(off),
                )
                tracks.forEach { track ->
                    DropdownMenuItem(
                        text = { Text(track.displayName) },
                        onClick = { pick(track) },
                        modifier = Modifier.menuChoice(isOn(track)),
                        trailingIcon = selectedCheck(isOn(track)),
                    )
                }
                if (translations.isNotEmpty()) {
                    val label = stringResource(Res.string.captions_auto_translate)
                    val current = translations.firstOrNull { isOn(it) }
                    DropdownMenuItem(
                        text = { Text(if (current != null) "$label · ${current.displayName}" else "$label ›") },
                        onClick = {
                            open = false
                            translateOpen = true
                        },
                        modifier = Modifier.menuChoice(current != null),
                        trailingIcon = selectedCheck(current != null),
                    )
                }
            }
        }
        // ~150 languages: a lazy list, so opening it does not compose every row.
        if (translateOpen) {
            AppDropdownMenu(expanded = true, onDismissRequest = { translateOpen = false }) {
                val recent = translations.inRecentCaptionLanguages(recentLanguages) { it.languageCode }
                LazyColumn(Modifier.size(width = 240.dp, height = 360.dp)) {
                    if (recent.isNotEmpty()) {
                        items(recent, key = { "recent-${it.id}" }) { track ->
                            DropdownMenuItem(
                                text = { Text(track.displayName) },
                                onClick = { pick(track) },
                                modifier = Modifier.menuChoice(isOn(track)),
                                trailingIcon = selectedCheck(isOn(track)),
                            )
                        }
                        item(key = "recent-divider") { MoreMenuDivider() }
                    }
                    items(translations, key = { it.id }) { track ->
                        DropdownMenuItem(
                            text = { Text(track.displayName) },
                            onClick = { pick(track) },
                            modifier = Modifier.menuChoice(isOn(track)),
                            trailingIcon = selectedCheck(isOn(track)),
                        )
                    }
                }
            }
        }
    }
}

/** Engine track kind for YouTube auto-translate languages (clones of a source track, one per language). */
private const val AUTO_TRANSLATE_KIND = "asrt"
