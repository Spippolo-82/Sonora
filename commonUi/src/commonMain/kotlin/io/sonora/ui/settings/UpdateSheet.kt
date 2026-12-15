package io.sonora.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppUpdateStatus
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DialogPrimaryButton
import io.ymusic.ui.DialogSecondaryButton
import io.ymusic.ui.ElevatedBarDialog
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.UpdateCheck
import io.ymusic.ui.UpdateDownload
import io.ymusic.ui.errorMessage
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.update_allow_install
import io.ymusic.ui.resources.update_ask_later
import io.ymusic.ui.resources.update_available_title
import io.ymusic.ui.resources.update_check
import io.ymusic.ui.resources.update_check_failed
import io.ymusic.ui.resources.update_checking
import io.ymusic.ui.resources.update_close
import io.ymusic.ui.resources.update_download
import io.ymusic.ui.resources.update_download_in_browser
import io.ymusic.ui.resources.update_downloading
import io.ymusic.ui.resources.update_failed
import io.ymusic.ui.resources.update_full_changelog
import io.ymusic.ui.resources.update_install_now
import io.ymusic.ui.resources.update_install_permission
import io.ymusic.ui.resources.update_install_permission_allow
import io.ymusic.ui.resources.update_installing
import io.ymusic.ui.resources.update_manual_hint
import io.ymusic.ui.resources.update_official_site
import io.ymusic.ui.resources.update_ready
import io.ymusic.ui.resources.update_up_to_date
import io.ymusic.ui.resources.update_version
import io.ymusic.ui.sheetMenus
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.DISK_FULL_CODE
import projectcommon.error.NETWORK_CODE

/**
 * The update prompt, one shape for every state of the release: the version, its brief notes, the full changelog, and
 * below them what the user's own download is doing.
 *
 * Progress and failure show only once the user has tapped "Download" this run: a background download is invisible
 * until then (it prompts only once ready), and "Download" joins it, retries it, or starts it. A ready installer turns
 * the main button into "Install now" however it was downloaded. A failure links the official download site. Without
 * the OS's install permission the user is asked to grant it; the browser download is offered only once an installer
 * has waited on that for a while.
 *
 * "Ask later" (and Back) hides it for the rest of this run, except that a download the user started brings it back
 * once ready; the next cold start or a "Check for update" asks again. A tap outside or a swipe does not close it.
 */
@Composable
fun UpdateSheet(graph: AppGraph, recheck: Int = 0) {
    val updates = graph.updates ?: return
    val status by updates.status.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    // Keyed on [recheck]: a manual "Check for update" brings back a release asked about later.
    var dismissedVersion by remember(recheck) { mutableStateOf<Int?>(null) }
    var requestedVersion by remember { mutableStateOf<Int?>(null) }
    val offer = status as? AppUpdateStatus.Offered ?: return
    val requested = requestedVersion == offer.versionCode
    val download = offer.download
    LaunchedEffect(requested && download is UpdateDownload.Ready) {
        if (requested && download is UpdateDownload.Ready) dismissedVersion = null
    }
    if (offer.versionCode == dismissedVersion) return
    if (!requested && download is UpdateDownload.Running && recheck == 0) return

    val blocked = updates.blockedReason
    val inPlace = blocked == null && offer.installInApp
    val askLater: () -> Unit = { dismissedVersion = offer.versionCode }
    val openDownloadPage: (() -> Unit)? = offer.downloadPage?.let { url -> { uriHandler.openUri(url) } }
    val ready = inPlace && download is UpdateDownload.Ready
    val version = stringResource(Res.string.update_version, offer.versionName)
    val subtitle = if (ready) "$version · ${stringResource(Res.string.update_ready)}" else version

    ElevatedBarDialog(
        title = stringResource(Res.string.update_available_title),
        onDismiss = askLater,
        dismissOnClickOutside = false,
        canScrollBackward = false,
        canScrollForward = false,
        subtitle = subtitle,
        icon = rememberVectorPainter(Symbols.Outlined.SystemUpdate),
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.update_ask_later), onClick = askLater)
            when {
                !inPlace -> DialogPrimaryButton(stringResource(Res.string.update_download), enabled = openDownloadPage != null) {
                    openDownloadPage?.invoke()
                }
                download is UpdateDownload.NeedsInstallPermission ->
                    DialogPrimaryButton(stringResource(Res.string.update_allow_install)) { updates.allowInstall() }
                download is UpdateDownload.Ready || download is UpdateDownload.InstallFailed ->
                    DialogPrimaryButton(stringResource(Res.string.update_install_now)) { updates.installAndRestart() }
                download is UpdateDownload.Installing || (requested && download is UpdateDownload.Running) ->
                    DialogPrimaryButton(stringResource(Res.string.update_install_now), enabled = false) {}
                else -> DialogPrimaryButton(stringResource(Res.string.update_download)) {
                    requestedVersion = offer.versionCode
                    updates.download()
                }
            }
        },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!sheetMenus) Note(subtitle)
            if (offer.notes.isNotBlank()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.large) {
                    Text(
                        offer.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 7,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
            }
            offer.changelogUrl?.let { url -> LinkButton(stringResource(Res.string.update_full_changelog)) { uriHandler.openUri(url) } }
            if (requested && download is UpdateDownload.Running) {
                Note(stringResource(Res.string.update_downloading, formatBytes(download.done), formatBytes(download.total)))
                LinearProgressIndicator(
                    progress = { if (download.total > 0) (download.done.toFloat() / download.total) else 0f },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
            }
            if (download is UpdateDownload.Installing) {
                Note(stringResource(Res.string.update_installing))
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 8.dp))
            }
            if (download is UpdateDownload.NeedsInstallPermission) {
                val browserLink = openDownloadPage?.takeIf { download.offerBrowser }
                Note(stringResource(if (browserLink != null) Res.string.update_install_permission else Res.string.update_install_permission_allow))
                browserLink?.let { LinkButton(stringResource(Res.string.update_download_in_browser), it) }
            }
            if ((requested && download is UpdateDownload.Failed) || download is UpdateDownload.InstallFailed) {
                val code = (download as? UpdateDownload.Failed)?.code ?: (download as UpdateDownload.InstallFailed).code
                Note(updateFailureMessage(code))
                openDownloadPage?.let { LinkButton(stringResource(Res.string.update_official_site), it) }
            }
            if (blocked != null) Note(stringResource(Res.string.update_manual_hint, stringResource(blocked)))
        }
    }
}

/** "Check for update" from the drawer: checking, then up to date or failed. A found update closes this ([onDone] true) and [UpdateSheet] takes over. */
@Composable
fun CheckUpdateSheet(graph: AppGraph, onDone: (found: Boolean) -> Unit) {
    val updates = graph.updates ?: return
    var result by remember { mutableStateOf<UpdateCheck?>(null) }
    LaunchedEffect(Unit) {
        val check = updates.checkNow()
        if (check == UpdateCheck.Found) onDone(true) else result = check
    }
    ElevatedBarDialog(
        title = stringResource(Res.string.update_check),
        onDismiss = { onDone(false) },
        canScrollBackward = false,
        canScrollForward = false,
        icon = rememberVectorPainter(Symbols.Outlined.SystemUpdate),
        buttons = { DialogSecondaryButton(stringResource(Res.string.update_close)) { onDone(false) } },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (result) {
                null -> {
                    PageLoadingIndicator(Modifier.size(32.dp))
                    Text(stringResource(Res.string.update_checking), style = MaterialTheme.typography.bodyLarge)
                }
                UpdateCheck.UpToDate -> {
                    Icon(Symbols.Rounded.CheckCircle, null, Modifier.size(24.dp), tint = DesignColors.BrandGreen)
                    Text(stringResource(Res.string.update_up_to_date), style = MaterialTheme.typography.bodyLarge)
                }
                else -> Text(
                    stringResource(Res.string.update_check_failed),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A failure the user can act on as its own message, any other as the code to report. */
@Composable
private fun updateFailureMessage(code: String): String =
    if (code == DISK_FULL_CODE || code == NETWORK_CODE) errorMessage(code) else stringResource(Res.string.update_failed, code)

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

@Composable
private fun LinkButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text, fontWeight = FontWeight.SemiBold) }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "${bytes / (1024 * 1024)} MB"
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
