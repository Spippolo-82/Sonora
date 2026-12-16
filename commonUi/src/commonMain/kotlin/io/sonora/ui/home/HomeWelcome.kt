package io.sonora.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.sonora.ui.widgets.PageNotice
import io.sonora.ui.widgets.PageNoticeAction
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.ScanAction
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_welcome_add_server
import io.ymusic.ui.resources.home_welcome_body
import io.ymusic.ui.resources.home_welcome_pick_folder
import io.ymusic.ui.resources.home_welcome_sources
import io.ymusic.ui.resources.home_welcome_title
import org.jetbrains.compose.resources.stringResource

/**
 * The Home while nothing fills it (YouTube off, no server, no song on the device, no podcast): a server to add, a
 * folder to scan ([scan], null where the shell can't pick one; [onPickFolder] switches the device on first), the
 * Sources page.
 */
@Composable
internal fun HomeWelcome(
    scan: ScanAction?,
    onAddServer: () -> Unit,
    onPickFolder: () -> Unit,
    onOpenSources: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scans = LocalScanController.current
    PageNotice(
        icon = Symbols.Outlined.LibraryMusic,
        title = stringResource(Res.string.home_welcome_title),
        detail = stringResource(Res.string.home_welcome_body),
        modifier = modifier,
        secondary = if (scan != null && scans != null) {
            PageNoticeAction(stringResource(Res.string.home_welcome_pick_folder), Symbols.Outlined.Folder) {
                onPickFolder()
                if (!scans.running) scans.start(scan)
            }
        } else {
            null
        },
        primary = PageNoticeAction(stringResource(Res.string.home_welcome_add_server), Symbols.Default.Add, onAddServer),
        tertiary = PageNoticeAction(stringResource(Res.string.home_welcome_sources), Symbols.Outlined.Settings, onOpenSources),
    )
}
