package io.sonora.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.feature.share.resources.Res
import io.sonora.feature.share.resources.share_close
import io.sonora.feature.share.resources.share_colors_cover
import io.sonora.feature.share.resources.share_colors_dark
import io.sonora.feature.share.resources.share_colors_theme
import io.sonora.feature.share.resources.share_image
import io.sonora.feature.share.resources.share_tab_card
import io.sonora.feature.share.resources.share_tab_link
import io.sonora.feature.share.resources.share_tab_lyrics
import io.sonora.feature.share.resources.share_title
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private enum class ShareTab(val label: StringResource) {
    Card(Res.string.share_tab_card),
    Lyrics(Res.string.share_tab_lyrics),
    Link(Res.string.share_tab_link),
}

/** The share sheet of [entity]: its card, a card of the lines it sings while it plays, and its link. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShareDialog(entity: CanonicalEntity, sheet: ShareSheetState) {
    val widgets = LocalSonoraWidgets.current
    val offer = remember(entity) { sheet.linkOffer(entity) }
    val lyrics = if (entity is CanonicalTrack) rememberPlayingLyrics(sheet.features, entity.uri) else null
    val pictures = remember(entity) { sheet.pictures }
    val tabs = buildList {
        if (pictures) add(ShareTab.Card)
        if (pictures && lyrics != null) add(ShareTab.Lyrics)
        if (offer != null) add(ShareTab.Link)
    }
    var chosen by remember(entity) { mutableStateOf<ShareTab?>(null) }
    val tab = chosen?.takeIf { it in tabs } ?: tabs.firstOrNull()
    var colors by remember { mutableStateOf(sheet.prefs.initialColors()) }
    var selection by remember(entity, lyrics) { mutableStateOf(lyrics?.let { defaultLyricsSelection(it, sheet.features) } ?: emptyList()) }
    val draft = remember(entity) { LinkDraft() }
    val layer = rememberGraphicsLayer()
    val scroll = rememberScrollState()
    val subject = shareSubject(entity)
    var busy by remember { mutableStateOf(false) }
    var error by remember(entity) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(tabs.isEmpty()) { if (tabs.isEmpty()) sheet.close() }

    widgets.BarDialog(
        title = stringResource(Res.string.share_title),
        onDismiss = sheet::close,
        canScrollBackward = scroll.canScrollBackward,
        canScrollForward = scroll.canScrollForward,
        buttons = {
            widgets.SecondaryButton(stringResource(Res.string.share_close), enabled = true, onClick = sheet::close)
            if (tab == ShareTab.Card || tab == ShareTab.Lyrics) {
                TextButton(
                    enabled = !busy && (tab == ShareTab.Card || selection.isNotEmpty()),
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                sharePicture(layer, sheet)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                sheet.log?.log(Logger.Level.WARN, "share card of ${entity.uri} failed", e)
                                error = widgets.errorMessage("E60088")
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { Text(stringResource(Res.string.share_image)) }
            }
        },
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (tabs.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tabs.forEach { widgets.Chip(stringResource(it.label), it == tab, null) { chosen = it } }
                }
            }
            when (tab) {
                ShareTab.Card, ShareTab.Lyrics -> {
                    ColorChoice(colors) { colors = it }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        ShareCardFrame(subject, colors, layer) { ink ->
                            if (tab == ShareTab.Card || lyrics == null) {
                                EntityCardContent(subject, ink)
                            } else {
                                LyricsCardContent(subject, selection.map { lyrics.lines[it].text }, ink)
                            }
                        }
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    if (tab == ShareTab.Lyrics && lyrics != null) {
                        LyricsLinePicker(lyrics, selection) { selection = toggleLine(selection, it) }
                    }
                }
                ShareTab.Link -> offer?.let { ShareLinkPage(entity, it, draft, sheet) }
                null -> Unit
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorChoice(colors: CardColors, onPick: (CardColors) -> Unit) {
    val widgets = LocalSonoraWidgets.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardColors.entries.forEach { widgets.Chip(stringResource(it.label), it == colors, null) { onPick(it) } }
    }
}

private val CardColors.label: StringResource get() = when (this) {
    CardColors.Cover -> Res.string.share_colors_cover
    CardColors.Theme -> Res.string.share_colors_theme
    CardColors.Dark -> Res.string.share_colors_dark
}

private suspend fun sharePicture(layer: GraphicsLayer, sheet: ShareSheetState) {
    val share = checkNotNull(sheet.platform.shareImage) { "the platform shares no pictures" }
    share(layer.toImageBitmap())
}
