package io.sonora.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.model.CanonicalEntity
import io.sonora.feature.share.resources.Res
import io.sonora.feature.share.resources.share_image
import io.sonora.feature.share.resources.share_link_copied
import io.sonora.feature.share.resources.share_link_copy
import io.sonora.feature.share.resources.share_link_create
import io.sonora.feature.share.resources.share_link_send
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The sheet's one action for its page: share the card's picture, make the link, then copy or send it. */
@Composable
internal fun ShareActions(
    entity: CanonicalEntity,
    tab: ShareTab,
    sheet: ShareSheetState,
    draft: LinkDraft,
    layer: GraphicsLayer,
    canShareCard: Boolean,
    modifier: Modifier,
) {
    val widgets = LocalSonoraWidgets.current
    val scope = rememberCoroutineScope()
    var busy by remember(entity) { mutableStateOf(false) }
    var error by remember(entity) { mutableStateOf<String?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            tab != ShareTab.Link -> MainButton(ShareIcon, stringResource(Res.string.share_image), enabled = canShareCard && !busy, busy = busy) {
                busy = true
                error = null
                scope.launch {
                    try {
                        val share = checkNotNull(sheet.platform.shareImage) { "the platform shares no pictures" }
                        share(layer.toImageBitmap())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        sheet.log?.log(Logger.Level.WARN, "share card of ${entity.uri} failed", e)
                        error = widgets.errorMessage("E60088")
                    } finally {
                        busy = false
                    }
                }
            }
            draft.link == null -> MainButton(LinkIcon, stringResource(Res.string.share_link_create), enabled = !draft.busy, busy = draft.busy) {
                draft.busy = true
                draft.error = null
                scope.launch {
                    try {
                        draft.link = sheet.createLink(entity, draft.options())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        sheet.log?.log(Logger.Level.WARN, "share link of ${entity.uri} failed", e)
                        draft.error = widgets.errorMessage("E60087")
                    } finally {
                        draft.busy = false
                    }
                }
            }
            else -> LinkReady(draft.link.orEmpty(), sheet)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun LinkReady(link: String, sheet: ShareSheetState) {
    val widgets = LocalSonoraWidgets.current
    val clipboard = LocalClipboard.current
    val snackbar = widgets.rememberSnackbar()
    val scope = rememberCoroutineScope()
    val copied = stringResource(Res.string.share_link_copied)
    val copy: () -> Unit = {
        scope.launch {
            clipboard.setClipEntry(plainTextClipEntry(link))
            snackbar(copied)
        }
    }
    val send = sheet.platform.shareText
    if (send == null) {
        MainButton(LinkIcon, stringResource(Res.string.share_link_copy), enabled = true, busy = false, onClick = copy)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(copy, Modifier.heightIn(min = MAIN_HEIGHT)) { Text(stringResource(Res.string.share_link_copy)) }
        MainButton(ShareIcon, stringResource(Res.string.share_link_send), enabled = true, busy = false, Modifier.weight(1f)) { send(link) }
    }
}

private val MAIN_HEIGHT = 56.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MainButton(icon: ImageVector, label: String, enabled: Boolean, busy: Boolean, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = MAIN_HEIGHT),
        shapes = ButtonDefaults.shapes(),
        contentPadding = ButtonDefaults.contentPaddingFor(MAIN_HEIGHT),
    ) {
        if (busy) {
            LocalSonoraWidgets.current.LoadingIndicator(Modifier.size(ButtonDefaults.iconSizeFor(MAIN_HEIGHT)))
        } else {
            Icon(icon, null, Modifier.size(ButtonDefaults.iconSizeFor(MAIN_HEIGHT)))
        }
        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(MAIN_HEIGHT)))
        Text(label, style = ButtonDefaults.textStyleFor(MAIN_HEIGHT))
    }
}
