package io.sonora.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.ShareLinkOffer
import io.sonora.feature.share.resources.Res
import io.sonora.feature.share.resources.share_colors_dynamic
import io.sonora.feature.share.resources.share_colors_static
import io.sonora.feature.share.resources.share_colors_theme
import io.sonora.feature.share.resources.share_lyrics_choose
import io.sonora.feature.share.resources.share_lyrics_hide
import io.sonora.feature.share.resources.share_tab_link
import io.sonora.feature.share.resources.share_tab_lyrics
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal enum class ShareTab { Card, Lyrics, Link }

/**
 * The share sheet of [entity]: its card, a card of lyrics lines for a song, and its link, side by side in a
 * pager; under them the mode, the page's options, and the one action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareSheet(entity: CanonicalEntity, sheet: ShareSheetState) {
    val subject = shareSubject(entity)
    val offer = remember(entity) { sheet.linkOffer(entity) }
    val pictures = remember(entity) { sheet.pictures }
    val track = entity as? CanonicalTrack
    val shared = if (pictures) rememberShareLyrics(sheet.features, track, sheet.log) else null
    val tabs = buildList {
        if (pictures) add(ShareTab.Card)
        if (shared != null) add(ShareTab.Lyrics)
        if (offer != null) add(ShareTab.Link)
    }
    if (tabs.isEmpty()) {
        LaunchedEffect(entity) { sheet.close() }
        return
    }
    val pager = rememberPagerState { tabs.size }
    val tab = tabs[pager.currentPage.coerceAtMost(tabs.lastIndex)]
    var colors by remember { mutableStateOf(sheet.prefs.initialColors()) }
    var selection by remember(entity, shared) { mutableStateOf(shared?.let { defaultLyricsSelection(it, sheet.features) }.orEmpty()) }
    var picking by remember(entity) { mutableStateOf(false) }
    val draft = remember(entity) { LinkDraft() }
    val cardLayer = rememberGraphicsLayer()
    val lyricsLayer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val kindLabel = subject.kind

    val sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismissRequest = sheet::close, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HorizontalPager(
                pager,
                contentPadding = PaddingValues(horizontal = if (tabs.size > 1) 48.dp else 24.dp),
                pageSpacing = 16.dp,
                verticalAlignment = Alignment.Top,
            ) { page ->
                when (tabs[page]) {
                    ShareTab.Card -> ShareCardFrame(subject, colors, cardLayer, Modifier.fillMaxWidth()) { EntityCardContent(subject, it) }
                    ShareTab.Lyrics -> ShareCardFrame(subject, colors, lyricsLayer, Modifier.fillMaxWidth()) { ink ->
                        LyricsCardContent(subject, selection.mapNotNull { shared?.lyrics?.lines?.getOrNull(it)?.text }, ink)
                    }
                    ShareTab.Link -> offer?.let { LinkPreview(entity, subject, it, draft, Modifier.fillMaxWidth()) }
                }
            }
            if (tabs.size > 1) {
                val labels = tabs.map { if (it == ShareTab.Card) kindLabel else stringResource(it.label) }
                ConnectedChoice(labels, pager.currentPage, fill = true, Modifier.fillMaxWidth().padding(horizontal = 24.dp)) { page ->
                    scope.launch { pager.animateScrollToPage(page) }
                }
            }
            if (tab != ShareTab.Link) {
                ConnectedChoice(CardColors.entries.map { stringResource(it.label) }, colors.ordinal, fill = false, Modifier) {
                    colors = CardColors.entries[it]
                }
            }
            if (tab == ShareTab.Link && offer is ShareLinkOffer.ServerMade && draft.link == null) {
                LinkOptions(offer, draft, Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            }
            ShareActions(
                entity = entity,
                tab = tab,
                sheet = sheet,
                draft = draft,
                layer = if (tab == ShareTab.Lyrics) lyricsLayer else cardLayer,
                canShareCard = tab == ShareTab.Card || selection.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
            if (tab == ShareTab.Lyrics && shared != null) {
                FilledTonalButton(onClick = { picking = !picking }) {
                    Text(stringResource(if (picking) Res.string.share_lyrics_hide else Res.string.share_lyrics_choose))
                }
                if (picking) {
                    val reveal = remember { BringIntoViewRequester() }
                    LaunchedEffect(reveal) { reveal.bringIntoView() }
                    LyricsLinePicker(
                        shared.lyrics,
                        selection,
                        Modifier.fillMaxWidth().bringIntoViewRequester(reveal).padding(horizontal = 24.dp),
                    ) { selection = toggleLine(selection, it) }
                }
            }
        }
    }
}

/** One choice among a few, as Material 3 Expressive's connected button group; [fill] spreads it across the width. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectedChoice(labels: List<String>, selected: Int, fill: Boolean, modifier: Modifier, onSelect: (Int) -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        labels.forEachIndexed { index, label ->
            ToggleButton(
                checked = index == selected,
                onCheckedChange = { onSelect(index) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = (if (fill) Modifier.weight(1f) else Modifier).semantics { role = Role.RadioButton },
            ) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private val ShareTab.label: StringResource get() = when (this) {
    ShareTab.Lyrics -> Res.string.share_tab_lyrics
    else -> Res.string.share_tab_link
}

private val CardColors.label: StringResource get() = when (this) {
    CardColors.Dynamic -> Res.string.share_colors_dynamic
    CardColors.Theme -> Res.string.share_colors_theme
    CardColors.Static -> Res.string.share_colors_static
}
