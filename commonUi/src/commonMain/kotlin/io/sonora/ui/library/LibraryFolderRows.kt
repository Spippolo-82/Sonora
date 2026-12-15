package io.sonora.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.MenuEntry
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreBucket
import io.ymusic.ui.DesignColors
import io.ymusic.ui.ItemActions
import io.ymusic.ui.ListSubStyle
import io.ymusic.ui.ListTitleStyle
import io.ymusic.ui.LocalRevealInFileManager
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.MoreMenuHitSize
import io.ymusic.ui.horizontalWheelScroll
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_crumb_root
import io.ymusic.ui.resources.library_folder
import io.ymusic.ui.resources.menu_download_location
import io.ymusic.ui.resources.menu_exclude_folder
import io.ymusic.ui.resources.menu_include_folder
import io.ymusic.ui.resources.menu_remove_folder
import io.ymusic.ui.spokenAs
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource

/** The crumb path from a root down to [bucketId], or null when it or any ancestor is gone. */
internal suspend fun crumbChain(store: BetterMediaStore, bucketId: Long): List<Pair<Long, String>>? {
    val chain = mutableListOf<Pair<Long, String>>()
    var id: Long? = bucketId
    while (id != null) {
        val bucket = store.findBucket(id) ?: return null
        chain.add(0, bucket.id to bucket.displayName)
        id = bucket.parentId
    }
    return chain
}

/** Saves the folder browse path as a flat [id, name, id, name, …] list. */
internal val CrumbPathSaver = listSaver<List<Pair<Long, String>>, Any>(
    save = { path -> path.flatMap { (id, name) -> listOf(id, name) } },
    restore = { flat -> flat.chunked(2).map { (id, name) -> id as Long to name as String } },
)

/** `Library › root › sub` — every crumb but the last navigates back up to it. */
@Composable
internal fun Breadcrumb(
    path: List<String>,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onNavigate: (depth: Int) -> Unit,
) {
    val scrollState = rememberScrollState()
    // Keep the deepest crumb (where you are) visible as the trail grows past the edge.
    LaunchedEffect(path.size) { scrollState.animateScrollTo(scrollState.maxValue) }
    Row(
        modifier
            .horizontalWheelScroll(scrollState)
            .horizontalScroll(scrollState)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CrumbText(stringResource(Res.string.library_crumb_root), last = path.isEmpty()) { onNavigate(0) }
        path.forEachIndexed { i, name ->
            Icon(
                Symbols.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                Modifier.size(16.dp),
                tint = DesignColors.InkFaint,
            )
            CrumbText(name, last = i == path.lastIndex) { onNavigate(i + 1) }
        }
    }
}

@Composable
private fun CrumbText(label: String, last: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = TextStyle(
            fontSize = 12.5.sp,
            fontWeight = if (last) FontWeight.Bold else FontWeight.Medium,
            color = if (last) DesignColors.Ink else DesignColors.InkSoft,
        ),
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = !last, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    )
}

@Composable
internal fun FolderRow(
    bucket: MediaStoreBucket,
    menu: ItemActions,
    isDownloadLocation: Boolean,
    inert: Boolean = false,
    onOpen: () -> Unit,
) {
    val contentAlpha = if (bucket.excluded || inert) 0.4f else 1f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !bucket.excluded && !inert, onClick = onOpen)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.alpha(contentAlpha)) { LibraryThumb(Symbols.Default.Folder, badge = null) }
        Column(Modifier.weight(1f).alpha(contentAlpha)) {
            Text(bucket.displayName, style = ListTitleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(Res.string.library_folder), style = ListSubStyle, modifier = Modifier.padding(top = 4.dp))
        }
        if (isDownloadLocation) {
            Icon(
                Symbols.Default.Download,
                contentDescription = null,
                tint = DesignColors.Accent,
                modifier = Modifier.padding(top = 10.dp).size(18.dp).spokenAs(stringResource(Res.string.menu_download_location)),
            )
        }
        if (inert) {
            // Holds the ⋮'s width so the row's text doesn't reflow.
            Spacer(Modifier.width(MoreMenuHitSize))
        } else {
            MoreMenu(menu, Modifier.padding(top = 2.dp), inFocusableItem = !bucket.excluded)
        }
    }
}

/** The folder-row overflow menu: a root folder offers Remove (un-add it); a subfolder offers Exclude,
 *  or Include when it's already excluded; any included folder can be toggled as the download location. */
@Composable
internal fun folderActions(
    bucket: MediaStoreBucket,
    onRemove: (MediaStoreBucket) -> Unit,
    onExclude: (MediaStoreBucket) -> Unit,
    onInclude: (MediaStoreBucket) -> Unit,
    isDownloadLocation: Boolean,
    onToggleDownloadLocation: ((MediaStoreBucket) -> Unit)?,
): ItemActions {
    val remove = stringResource(Res.string.menu_remove_folder)
    val exclude = stringResource(Res.string.menu_exclude_folder)
    val include = stringResource(Res.string.menu_include_folder)
    val downloadLocation = stringResource(Res.string.menu_download_location)
    val revealInFileManager = LocalRevealInFileManager.current
    val revealInFileManagerLabel = revealInFileManager?.let { stringResource(it.label) }
    return ItemActions(
        buildList {
            when {
                bucket.parentId == null -> add(MenuEntry(remove, MenuIcons.Remove) { onRemove(bucket) })
                bucket.excluded -> add(MenuEntry(include, MenuIcons.Include) { onInclude(bucket) })
                else -> add(MenuEntry(exclude, MenuIcons.Exclude) { onExclude(bucket) })
            }
            if (onToggleDownloadLocation != null && !bucket.excluded) {
                add(MenuEntry(downloadLocation, MenuIcons.DownloadLocation) { onToggleDownloadLocation(bucket) })
            }
            if (revealInFileManager != null && revealInFileManagerLabel != null) {
                add(MenuEntry(revealInFileManagerLabel, MenuIcons.RevealInFileManager) { revealInFileManager.reveal(bucket.uri.toString()) })
            }
        },
        checked = if (isDownloadLocation) setOf(downloadLocation) else emptySet(),
    )
}

internal val MediaStoreBucket.displayName: String get() = aliasName?.takeIf(String::isNotBlank) ?: name
