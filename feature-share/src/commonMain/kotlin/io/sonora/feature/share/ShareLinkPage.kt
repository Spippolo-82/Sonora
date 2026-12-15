package io.sonora.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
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
import io.sonora.feature.share.resources.share_link_description
import io.sonora.feature.share.resources.share_link_downloadable
import io.sonora.feature.share.resources.share_link_expiry
import io.sonora.feature.share.resources.share_link_page_note
import io.sonora.feature.share.resources.share_link_public_note
import io.sonora.feature.share.resources.share_link_ready
import io.sonora.feature.share.resources.share_link_web_note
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

    fun options() = ShareLinkOptions(expiry, description.trim(), downloadable)
}

/** The link's page among the cards: what it opens, and the link once made. */
@Composable
internal fun LinkPreview(entity: CanonicalEntity, subject: ShareSubject, offer: ShareLinkOffer, draft: LinkDraft, modifier: Modifier) {
    val note = when {
        offer is ShareLinkOffer.ServerMade -> Res.string.share_link_public_note
        entity.uri.sourceType == YOUTUBE_SOURCE -> Res.string.share_link_web_note
        else -> Res.string.share_link_page_note
    }
    Surface(modifier, shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(24.dp)) {
            Icon(LinkIcon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(20.dp))
            Text(subject.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            subject.subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(20.dp))
            val link = draft.link
            if (link == null) {
                Text(stringResource(note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(stringResource(Res.string.share_link_ready), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                SelectionContainer { Text(link, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary) }
            }
            draft.error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** A server link's choices, before it is made: expiry, description and, where offered, downloads. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LinkOptions(offer: ShareLinkOffer.ServerMade, draft: LinkDraft, modifier: Modifier) {
    val widgets = LocalSonoraWidgets.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.share_link_expiry), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ShareExpiry.entries.forEach { expiry ->
                    widgets.Chip(stringResource(expiry.label), draft.expiry == expiry, null) { draft.expiry = expiry }
                }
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
}

private val ShareExpiry.label: StringResource get() = when (this) {
    ShareExpiry.ServerDefault -> Res.string.share_expiry_default
    ShareExpiry.Day -> Res.string.share_expiry_day
    ShareExpiry.Week -> Res.string.share_expiry_week
    ShareExpiry.Month -> Res.string.share_expiry_month
    ShareExpiry.Year -> Res.string.share_expiry_year
}
