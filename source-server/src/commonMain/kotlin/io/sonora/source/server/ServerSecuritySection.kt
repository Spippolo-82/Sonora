package io.sonora.source.server

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.sonora.core.design.LocalSonoraPages
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.source.server.resources.Res
import io.sonora.source.server.resources.server_cert_only
import io.sonora.source.server.resources.server_cert_only_hint
import io.sonora.source.server.resources.server_cert_only_self_signed
import io.sonora.source.server.resources.server_cert_only_unrecognized
import io.sonora.source.server.resources.server_cert_reading
import io.sonora.source.server.resources.server_cert_row_changed
import io.sonora.source.server.resources.server_cert_self_signed
import io.sonora.source.server.resources.server_cert_title
import io.sonora.source.server.resources.server_cert_unreadable
import io.sonora.source.server.resources.server_cert_unrecognized
import io.sonora.source.server.resources.server_cert_unrecognized_trusted
import io.sonora.source.server.resources.server_cert_valid
import io.sonora.source.server.resources.server_cleartext_off
import io.sonora.source.server.resources.server_cleartext_since
import io.sonora.source.server.resources.server_cleartext_title
import io.sonora.source.server.resources.server_password_row
import io.sonora.source.server.resources.server_password_row_blocked
import io.sonora.source.server.resources.server_password_row_hint
import io.sonora.source.server.resources.server_security
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import projectcommon.net.PresentedCertificate
import projectcommon.net.ServerTrust

/**
 * The account form's Security group for the server at [url]: its certificate over https, the consent to
 * plain http outside the user's network ([cleartextSince], 0 while not given), and, where the server
 * [takesPassword] in place of a token, whether the user lets it have it.
 */
@Composable
internal fun ServerSecuritySection(
    url: String,
    publicHttp: Boolean,
    cleartextSince: Long,
    onCleartext: (Boolean) -> Unit,
    takesPassword: Boolean,
    plainPassword: Boolean,
    onPlainPassword: (Boolean) -> Unit,
) {
    val https = ServerTrust.endpointOf(url) != null
    if (!https && !publicHttp && !takesPassword) return
    val widgets = LocalSonoraWidgets.current
    val pages = LocalSonoraPages.current
    Text(
        stringResource(Res.string.server_security),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
    var reviewing by remember { mutableStateOf(false) }
    widgets.SegmentedList(Modifier.fillMaxWidth()) {
        if (https) CertificateTiles(url) { reviewing = true }
        if (publicHttp) {
            widgets.ToggleTile(
                title = stringResource(Res.string.server_cleartext_title),
                supporting = if (cleartextSince > 0) {
                    stringResource(Res.string.server_cleartext_since, pages.shortDate(cleartextSince))
                } else {
                    stringResource(Res.string.server_cleartext_off)
                },
                icon = LockOpenIcon,
                checked = cleartextSince > 0,
                enabled = true,
                onCheckedChange = onCleartext,
            )
        }
        if (takesPassword) {
            val allowed = !isPublicHttp(url)
            widgets.ToggleTile(
                title = stringResource(Res.string.server_password_row),
                supporting = stringResource(if (allowed) Res.string.server_password_row_hint else Res.string.server_password_row_blocked),
                icon = PasswordIcon,
                checked = plainPassword && allowed,
                enabled = allowed,
                onCheckedChange = onPlainPassword,
            )
        }
    }
    if (reviewing) CertificateReview(url, onDismiss = { reviewing = false }, onChanged = { reviewing = false })
}

@Composable
private fun CertificateTiles(url: String, onReview: () -> Unit) {
    val widgets = LocalSonoraWidgets.current
    val pages = LocalSonoraPages.current
    val trusted by ServerTrust.trusted.collectAsState()
    val endpoint = ServerTrust.endpointOf(url) ?: return
    val known = trusted[endpoint]
    var presented by remember(endpoint) { mutableStateOf<PresentedCertificate?>(null) }
    var unreadable by remember(endpoint) { mutableStateOf(false) }
    LaunchedEffect(endpoint, known?.sha256) {
        delay(TYPING_PAUSE_MS)
        try {
            presented = ServerTrust.presented(url)
            unreadable = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The row says so; the sheet it opens reads again and shows why.
            unreadable = true
        }
    }
    val now = presented
    val supporting = when {
        known != null && now != null && now.sha256 != known.sha256 -> stringResource(Res.string.server_cert_row_changed)
        known != null && known.valid -> stringResource(Res.string.server_cert_valid, known.issuer, pages.shortDate(known.notAfterMs))
        known != null && known.selfSigned -> stringResource(Res.string.server_cert_self_signed, pages.shortDate(known.trustedAtMs))
        known != null -> stringResource(Res.string.server_cert_unrecognized_trusted, pages.shortDate(known.trustedAtMs))
        now != null && now.valid -> stringResource(Res.string.server_cert_valid, now.issuer, pages.shortDate(now.notAfterMs))
        now != null -> stringResource(Res.string.server_cert_unrecognized)
        unreadable -> stringResource(Res.string.server_cert_unreadable)
        else -> stringResource(Res.string.server_cert_reading)
    }
    widgets.ListTile(stringResource(Res.string.server_cert_title), supporting, VerifiedUserIcon, { widgets.ListTileChevron() }, onReview)
    val forced = known != null && !known.valid
    widgets.ToggleTile(
        title = stringResource(Res.string.server_cert_only),
        supporting = stringResource(
            when {
                !forced -> Res.string.server_cert_only_hint
                known?.selfSigned == true -> Res.string.server_cert_only_self_signed
                else -> Res.string.server_cert_only_unrecognized
            },
        ),
        icon = FingerprintIcon,
        checked = known?.only == true,
        enabled = !forced && (known != null || now?.valid == true),
        onCheckedChange = { only ->
            if (only) now?.let { ServerTrust.trust(it, only = true) } else ServerTrust.forget(endpoint)
        },
    )
}

private const val TYPING_PAUSE_MS = 600L
