package io.sonora.ui.library

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.sonora.ui.widgets.PageNotice
import io.sonora.ui.widgets.PageNoticeAction
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.ChipTapArea
import io.ymusic.ui.ChipTextSize
import io.ymusic.ui.DesignColors
import io.ymusic.ui.ScanAction
import io.ymusic.ui.ScanController
import io.ymusic.ui.SortControl
import io.ymusic.ui.SortState
import io.ymusic.ui.chipPadding
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_add_folder
import io.ymusic.ui.resources.library_empty
import io.ymusic.ui.resources.library_empty_detail
import io.ymusic.ui.resources.library_pick_folder
import io.ymusic.ui.resources.library_rescan
import io.ymusic.ui.resources.library_scanning
import io.ymusic.ui.resources.library_scanning_count
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** First-open state: nothing indexed yet — just the scan call-to-action. */
@Composable
internal fun EmptyLibrary(scan: ScanAction?, controller: ScanController?) {
    Box(Modifier.fillMaxSize()) {
        val count = controller?.scanned
        val label = when {
            controller?.running == true && count != null -> stringResource(Res.string.library_scanning_count, count)
            controller?.running == true -> stringResource(Res.string.library_scanning)
            else -> stringResource(Res.string.library_pick_folder)
        }
        PageNotice(
            icon = Symbols.Outlined.LibraryMusic,
            title = stringResource(Res.string.library_empty),
            detail = stringResource(Res.string.library_empty_detail).takeIf { scan != null && controller != null },
            primary = if (scan != null && controller != null) {
                PageNoticeAction(label, Symbols.Default.Folder) { if (!controller.running) controller.start(scan) }
            } else {
                null
            },
        )
        ScanProgressLine(controller, Modifier.align(Alignment.TopCenter))
    }
}

/** A running scan's progress, shown over the Library on every tab: a thin indeterminate line, as the
 *  Rust desktop app's. */
@Composable
internal fun ScanProgressLine(controller: ScanController?, modifier: Modifier = Modifier) {
    if (controller?.running != true) return
    val label = stringResource(Res.string.library_scanning)
    LinearProgressIndicator(
        modifier = modifier.fillMaxWidth().height(2.dp).semantics { contentDescription = label },
        color = DesignColors.Accent,
        trackColor = Color.Transparent,
        strokeCap = StrokeCap.Butt,
        gapSize = 0.dp,
    )
}

/** The outlined pill that starts a scan; while one runs it shows the live scanned count off the
 *  app-level [controller], so the count keeps updating even after the pill leaves composition. */
@Composable
private fun ScanPill(scan: ScanAction, controller: ScanController, label: String) {
    val count = controller.scanned
    ChipTapArea({ controller.start(scan) }, enabled = !controller.running) { indication ->
        Text(
            when {
                controller.running && count != null -> stringResource(Res.string.library_scanning_count, count)
                controller.running -> stringResource(Res.string.library_scanning)
                else -> label
            },
            style = TextStyle(fontSize = ChipTextSize, fontWeight = FontWeight.Medium, color = DesignColors.Ink),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .border(1.dp, DesignColors.OutlineSoft, RoundedCornerShape(999.dp))
                .then(indication)
                .chipPadding(),
        )
    }
}

/** The Folders tab toolbar: add-folder pill + rescan on the left, sort on the right. Any side may
 *  be absent (an empty root has no sort; no scan controller means no scan controls). */
@Composable
internal fun FoldersToolbar(
    scan: ScanAction?,
    rescan: ScanAction?,
    scanController: ScanController?,
    sort: SortState?,
    sortLabels: List<StringResource>,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (scan != null && scanController != null) {
            ScanPill(scan, scanController, label = stringResource(Res.string.library_add_folder))
        }
        if (rescan != null && scanController != null) {
            RescanButton(rescan, scanController)
        }
        Spacer(Modifier.weight(1f))
        if (sort != null) SortControl(sortLabels, sort)
    }
}

@Composable
internal fun RescanButton(rescan: ScanAction, controller: ScanController) {
    ActionIcon(
        Symbols.Default.Refresh,
        stringResource(Res.string.library_rescan),
        tint = DesignColors.InkSoft,
        enabled = !controller.running,
    ) {
        controller.start(rescan)
    }
}
