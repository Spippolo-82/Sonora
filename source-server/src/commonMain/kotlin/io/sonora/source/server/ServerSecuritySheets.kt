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
import androidx.compose.ui.unit.dp
import io.sonora.core.design.LocalSonoraPages
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.design.ServerCertificateSlot
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerSource
import io.sonora.source.server.resources.Res
import io.sonora.source.server.resources.server_cert_changed_body
import io.sonora.source.server.resources.server_cert_changed_title
import io.sonora.source.server.resources.server_cert_close
import io.sonora.source.server.resources.server_cert_expired_body
import io.sonora.source.server.resources.server_cert_expired_title
import io.sonora.source.server.resources.server_cert_expires
import io.sonora.source.server.resources.server_cert_fingerprint
import io.sonora.source.server.resources.server_cert_fingerprint_before
import io.sonora.source.server.resources.server_cert_fingerprint_now
import io.sonora.source.server.resources.server_cert_forget
import io.sonora.source.server.resources.server_cert_issuer
import io.sonora.source.server.resources.server_cert_reading
import io.sonora.source.server.resources.server_cert_title
import io.sonora.source.server.resources.server_cert_trust
import io.sonora.source.server.resources.server_cert_trust_new
import io.sonora.source.server.resources.server_cert_unknown_body
import io.sonora.source.server.resources.server_cert_unknown_title
import io.sonora.source.server.resources.server_cleartext_anyway
import io.sonora.source.server.resources.server_cleartext_body
import io.sonora.source.server.resources.server_cleartext_title
import io.sonora.source.server.resources.server_password_at_home
import io.sonora.source.server.resources.server_password_body
import io.sonora.source.server.resources.server_password_over_https
import io.sonora.source.server.resources.server_password_refused
import io.sonora.source.server.resources.server_password_send
import io.sonora.source.server.resources.server_password_title
import io.sonora.source.server.resources.server_try_https
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.stringResource
import projectcommon.net.PresentedCertificate
import projectcommon.net.ServerTrust
import projectcommon.net.TrustedCertificate
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * A server's certificate. Where a connection would refuse it (unknown to the device, or another than [known],
 * the one the user trusted) the sheet asks whether to trust it; otherwise it shows it, with Forget for a trusted one.
 */
@OptIn(ExperimentalTime::class)
@Composable
internal fun CertificateSheet(
    presented: PresentedCertificate,
    known: TrustedCertificate?,
    onDismiss: () -> Unit,
    onTrust: () -> Unit,
    onForget: (() -> Unit)? = null,
) {
    val widgets = LocalSonoraWidgets.current
    val pages = LocalSonoraPages.current
    val changed = known != null && known.sha256 != presented.sha256
    val asks = presented.refused(known)
    val expired = presented.notAfterMs < Clock.System.now().toEpochMilliseconds()
    widgets.Sheet(
        title = stringResource(
            when {
                !asks -> Res.string.server_cert_title
                changed -> Res.string.server_cert_changed_title
                expired -> Res.string.server_cert_expired_title
                else -> Res.string.server_cert_unknown_title
            },
        ),
        subtitle = endpointLabel(presented.endpoint),
        icon = when {
            !asks -> VerifiedUserIcon
            changed -> GppBadIcon
            else -> GppMaybeIcon
        },
        onDismiss = onDismiss,
        actions = {
            when {
                asks -> {
                    widgets.CancelButton(onDismiss)
                    widgets.PrimaryButton(stringResource(if (changed) Res.string.server_cert_trust_new else Res.string.server_cert_trust), true, onTrust)
                }
                known != null && onForget != null -> {
                    widgets.SecondaryButton(stringResource(Res.string.server_cert_forget), true, onForget)
                    widgets.PrimaryButton(stringResource(Res.string.server_cert_close), true, onDismiss)
                }
                else -> widgets.PrimaryButton(stringResource(Res.string.server_cert_close), true, onDismiss)
            }
        },
    ) {
        if (asks) {
            SheetParagraph(
                stringResource(
                    when {
                        changed -> Res.string.server_cert_changed_body
                        expired -> Res.string.server_cert_expired_body
                        else -> Res.string.server_cert_unknown_body
                    },
                ),
            )
        }
        widgets.SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            if (changed && known != null) {
                widgets.CodeTile(stringResource(Res.string.server_cert_fingerprint_before), fingerprintLines(known.sha256), null, false)
                widgets.CodeTile(stringResource(Res.string.server_cert_fingerprint_now), fingerprintLines(presented.sha256), null, true)
                widgets.ListTile(stringResource(Res.string.server_cert_expires), pages.shortDate(presented.notAfterMs), null, null, null)
            } else {
                widgets.ListTile(stringResource(Res.string.server_cert_issuer), presented.issuer, null, null, null)
                widgets.ListTile(stringResource(Res.string.server_cert_expires), pages.shortDate(presented.notAfterMs), null, null, null)
                widgets.CodeTile(stringResource(Res.string.server_cert_fingerprint), fingerprintLines(presented.sha256), null, true)
            }
        }
    }
}

/** Asks before a server is reached over plain http outside the user's network. */
@Composable
internal fun CleartextSheet(url: String, onDismiss: () -> Unit, onHttps: () -> Unit, onConnect: () -> Unit) {
    val widgets = LocalSonoraWidgets.current
    widgets.Sheet(
        title = stringResource(Res.string.server_cleartext_title),
        subtitle = url,
        icon = LockOpenIcon,
        onDismiss = onDismiss,
        actions = {
            widgets.SecondaryButton(stringResource(Res.string.server_cleartext_anyway), true, onConnect)
            widgets.PrimaryButton(stringResource(Res.string.server_try_https), true, onHttps)
        },
    ) {
        SheetParagraph(stringResource(Res.string.server_cleartext_body))
    }
}

/**
 * Asks before the password itself goes to a server that takes no one-time token. Where that is not
 * [allowedHere] (plain http outside the user's network) the only way on is https.
 */
@Composable
internal fun PasswordSheet(url: String, allowedHere: Boolean, onDismiss: () -> Unit, onHttps: () -> Unit, onSend: () -> Unit) {
    val widgets = LocalSonoraWidgets.current
    val tail = when {
        !allowedHere -> Res.string.server_password_refused
        url.startsWith("https://", ignoreCase = true) -> Res.string.server_password_over_https
        else -> Res.string.server_password_at_home
    }
    widgets.Sheet(
        title = stringResource(Res.string.server_password_title),
        subtitle = url,
        icon = PasswordIcon,
        onDismiss = onDismiss,
        actions = {
            widgets.CancelButton(onDismiss)
            if (allowedHere) {
                widgets.PrimaryButton(stringResource(Res.string.server_password_send), true, onSend)
            } else {
                widgets.PrimaryButton(stringResource(Res.string.server_try_https), true, onHttps)
            }
        },
    ) {
        SheetParagraph(stringResource(Res.string.server_password_body) + " " + stringResource(tail))
    }
}

@Composable
internal fun SheetParagraph(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
    )
}

internal class ServerCertificateSlotImpl : ServerCertificateSlot {
    override val id: String = "server.certificate"
    override val ownerId: String = ServerSource.SOURCE_TYPE

    @Composable
    override fun Content(account: ServerAccount, onDismiss: () -> Unit, onTrusted: () -> Unit) =
        CertificateReview(account.baseUrl, onDismiss, onTrusted)
}

/** Reads what [url]'s server presents and shows it in a [CertificateSheet]; [onChanged] follows Trust or Forget. */
@Composable
internal fun CertificateReview(url: String, onDismiss: () -> Unit, onChanged: () -> Unit) {
    val widgets = LocalSonoraWidgets.current
    val trusted by ServerTrust.trusted.collectAsState()
    val known = ServerTrust.endpointOf(url)?.let { trusted[it] }
    var presented by remember(url) { mutableStateOf<PresentedCertificate?>(null) }
    var failure by remember(url) { mutableStateOf<String?>(null) }
    LaunchedEffect(url) {
        try {
            presented = ServerTrust.presented(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = signInErrorText(e)
        }
    }
    val certificate = presented
    if (certificate != null) {
        CertificateSheet(
            certificate,
            known,
            onDismiss,
            onTrust = {
                ServerTrust.trust(certificate, only = known?.only == true)
                onChanged()
            },
            onForget = {
                ServerTrust.forget(certificate.endpoint)
                onChanged()
            },
        )
        return
    }
    widgets.Sheet(
        title = stringResource(Res.string.server_cert_title),
        subtitle = ServerTrust.endpointOf(url)?.let(::endpointLabel),
        icon = VerifiedUserIcon,
        onDismiss = onDismiss,
        actions = { widgets.PrimaryButton(stringResource(Res.string.server_cert_close), true, onDismiss) },
    ) {
        SheetParagraph(failure ?: stringResource(Res.string.server_cert_reading))
    }
}
