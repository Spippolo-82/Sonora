package io.sonora.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.spi.ShareExpiry
import io.sonora.core.spi.ShareLinkOffer
import io.sonora.core.spi.ShareLinkOptions
import io.sonora.feature.share.resources.Res
import io.sonora.feature.share.resources.share_expiry_day
import io.sonora.feature.share.resources.share_expiry_default
import io.sonora.feature.share.resources.share_expiry_month
import io.sonora.feature.share.resources.share_expiry_week
import io.sonora.feature.share.resources.share_expiry_year
import io.sonora.feature.share.resources.share_link_copied
import io.sonora.feature.share.resources.share_link_copy
import io.sonora.feature.share.resources.share_link_create
import io.sonora.feature.share.resources.share_link_description
import io.sonora.feature.share.resources.share_link_downloadable
import io.sonora.feature.share.resources.share_link_expiry
import io.sonora.feature.share.resources.share_link_page_note
import io.sonora.feature.share.resources.share_link_public_note
import io.sonora.feature.share.resources.share_link_send
import io.sonora.feature.share.resources.share_link_web_note
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val YOUTUBE_SOURCE = "youtube"

/** What the user has chosen for a link, and the link once made. */
internal class LinkDraft {
    var expiry by mutableStateOf(ShareExpiry.ServerDefault)
    var description by mutableStateOf("")
    var downloadable by mutableStateOf(false)
    var link by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

/** The link tab: a server's own share link with its choices, or the page that opens the entity. */
@Composable
internal fun ShareLinkPage(entity: CanonicalEntity, offer: ShareLinkOffer, draft: LinkDraft, sheet: ShareSheetState) {
    val widgets = LocalSonoraWidgets.current
    val scope = rememberCoroutineScope()
    val note = when {
        offer is ShareLinkOffer.ServerMade -> Res.string.share_link_public_note
        entity.uri.sourceType == YOUTUBE_SOURCE -> Res.string.share_link_web_note
        else -> Res.string.share_link_page_note
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val link = draft.link
        if (link != null) {
            LinkResult(link, sheet)
            return@Column
        }
        if (offer is ShareLinkOffer.ServerMade) ServerLinkChoices(offer, draft)
        draft.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        widgets.FormActions(
            confirmLabel = stringResource(Res.string.share_link_create),
            onConfirm = {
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
            },
            onCancel = null,
            enabled = true,
            busy = draft.busy,
        )
    }
}

private fun LinkDraft.options() = ShareLinkOptions(expiry, description.trim(), downloadable)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerLinkChoices(offer: ShareLinkOffer.ServerMade, draft: LinkDraft) {
    val widgets = LocalSonoraWidgets.current
    Text(stringResource(Res.string.share_link_expiry), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ShareExpiry.entries.forEach { expiry ->
            widgets.Chip(stringResource(expiry.label), draft.expiry == expiry, null) { draft.expiry = expiry }
        }
    }
    widgets.TextField(
        draft.description,
        { draft.description = it },
        stringResource(Res.string.share_link_description),
        Modifier.fillMaxWidth(),
        KeyboardOptions.Default,
        VisualTransformation.None,
    )
    if (offer.downloadable) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.share_link_downloadable), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            widgets.Switch(draft.downloadable) { draft.downloadable = it }
        }
    }
}

private val ShareExpiry.label: StringResource get() = when (this) {
    ShareExpiry.ServerDefault -> Res.string.share_expiry_default
    ShareExpiry.Day -> Res.string.share_expiry_day
    ShareExpiry.Week -> Res.string.share_expiry_week
    ShareExpiry.Month -> Res.string.share_expiry_month
    ShareExpiry.Year -> Res.string.share_expiry_year
}

@Composable
private fun LinkResult(link: String, sheet: ShareSheetState) {
    val widgets = LocalSonoraWidgets.current
    val clipboard = LocalClipboard.current
    val snackbar = widgets.rememberSnackbar()
    val scope = rememberCoroutineScope()
    val copied = stringResource(Res.string.share_link_copied)
    SelectionContainer {
        Text(link, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        widgets.SecondaryButton(stringResource(Res.string.share_link_copy), enabled = true) {
            scope.launch {
                clipboard.setClipEntry(plainTextClipEntry(link))
                snackbar(copied)
            }
        }
        sheet.platform.shareText?.let { shareText ->
            widgets.SecondaryButton(stringResource(Res.string.share_link_send), enabled = true) { shareText(link) }
        }
    }
}
