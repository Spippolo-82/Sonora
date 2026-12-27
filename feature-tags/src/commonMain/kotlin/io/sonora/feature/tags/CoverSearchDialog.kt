package io.sonora.feature.tags

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ShowcaseButton
import io.sonora.core.design.SonoraTheme
import io.sonora.feature.tags.resources.Res
import io.sonora.feature.tags.resources.tag_cover_field
import io.sonora.feature.tags.resources.tag_cover_hint
import io.sonora.feature.tags.resources.tag_cover_none
import io.sonora.feature.tags.resources.tag_cover_none_hint
import io.sonora.feature.tags.resources.tag_cover_pick
import io.sonora.feature.tags.resources.tag_cover_search
import io.sonora.feature.tags.resources.tag_cover_use
import io.sonora.feature.tags.resources.tag_kind_album
import io.sonora.feature.tags.resources.tag_kind_compilation
import io.sonora.feature.tags.resources.tag_kind_ep
import io.sonora.feature.tags.resources.tag_kind_live
import io.sonora.feature.tags.resources.tag_kind_single
import io.sonora.feature.tags.resources.tag_kind_soundtrack
import org.jetbrains.compose.resources.stringResource

/** The covers found, as thumbnails; the first is picked already. [busy] while the picked one downloads. */
@Composable
internal fun CoverSearchDialog(
    search: OnlineSearch<CoverResults>,
    busy: Boolean,
    error: String?,
    onUse: (CoverMatch) -> Unit,
    onPickFile: (() -> Unit)?,
    onBack: () -> Unit,
) {
    val widgets = SonoraTheme.widgets
    val covers = search.found?.covers.orEmpty()
    var chosen by remember(covers) { mutableStateOf(covers.firstOrNull()) }
    OnlineSearchDialog(
        search,
        title = stringResource(Res.string.tag_cover_search),
        hint = stringResource(Res.string.tag_cover_hint),
        fieldLabel = stringResource(Res.string.tag_cover_field),
        busy = busy,
        onBack = onBack,
        primary = chosen?.let { cover ->
            { widgets.PrimaryButton(stringResource(Res.string.tag_cover_use), enabled = !busy) { onUse(cover) } }
        },
    ) {
        if (error != null) {
            Text(error, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        if (covers.isEmpty()) {
            SonoraTheme.pages.PageNotice(
                SearchIcon,
                stringResource(Res.string.tag_cover_none),
                stringResource(Res.string.tag_cover_none_hint),
                primary = onPickFile?.let { ShowcaseButton(FolderIcon, stringResource(Res.string.tag_cover_pick), it) },
                tertiary = null,
                Modifier.fillMaxWidth(),
            )
        } else {
            CoverGrid(covers, chosen, enabled = !busy) { chosen = it }
        }
    }
}

@Composable
private fun CoverGrid(covers: List<CoverMatch>, chosen: CoverMatch?, enabled: Boolean, onChoose: (CoverMatch) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        val columns = if (maxWidth > 440.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            covers.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    row.forEach { cover -> CoverTile(cover, cover == chosen, enabled, Modifier.weight(1f)) { onChoose(cover) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CoverTile(cover: CoverMatch, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .then(if (selected) Modifier.border(3.dp, scheme.primary, RoundedCornerShape(20.dp)).padding(6.dp) else Modifier),
        ) {
            SonoraTheme.widgets.Artwork(cover.thumbnailUrl, shape, Modifier.fillMaxSize().clip(shape)) {
                Icon(AlbumIcon, null, Modifier.size(40.dp), tint = scheme.onSurfaceVariant)
            }
            if (selected) {
                Icon(CheckCircleIcon, null, Modifier.align(Alignment.BottomEnd).padding(8.dp).size(28.dp), tint = scheme.primaryContainer)
            }
        }
        Text(
            cover.title,
            Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val kind = when (cover.kind) {
            ReleaseKind.Album -> Res.string.tag_kind_album
            ReleaseKind.Single -> Res.string.tag_kind_single
            ReleaseKind.Ep -> Res.string.tag_kind_ep
            ReleaseKind.Live -> Res.string.tag_kind_live
            ReleaseKind.Compilation -> Res.string.tag_kind_compilation
            ReleaseKind.Soundtrack -> Res.string.tag_kind_soundtrack
            null -> null
        }?.let { stringResource(it) }
        Text(
            listOfNotNull(kind, cover.year.ifEmpty { null }).joinToString(" · "),
            Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
