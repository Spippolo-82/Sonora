package io.sonora.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.ServerCertificateSlot
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAuthException
import io.sonora.core.spi.server.ServerPasswordNeededException
import io.sonora.ui.widgets.PageNotice
import io.sonora.ui.widgets.PageNoticeAction
import io.ymusic.ui.UiText
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resolve
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_all_sources
import io.ymusic.ui.resources.nd_bad_credentials
import io.ymusic.ui.resources.nd_certificate_invalid
import io.ymusic.ui.resources.nd_connection_error
import io.ymusic.ui.resources.nd_edit_account
import io.ymusic.ui.resources.page_load_failed
import io.ymusic.ui.resources.retry
import io.ymusic.ui.resources.server_cert_changed_detail
import io.ymusic.ui.resources.server_cert_changed_notice
import io.ymusic.ui.resources.server_cert_review
import io.ymusic.ui.resources.server_password_needed
import kmphttp.HttpStatusException
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.NETWORK_CODE
import projectcommon.error.codedError
import projectcommon.error.isCertificateFailure
import projectcommon.net.ServerTrust

/** What a music server's failure is to the user: something to fix (network, certificate, credentials) or a code to report. */
internal sealed interface ServerFailure {
    data object Network : ServerFailure
    data object Certificate : ServerFailure
    data object Credentials : ServerFailure

    /** The server takes only the password itself, which the account form asks about. */
    data object Password : ServerFailure
    data class Technical(val code: String) : ServerFailure
}

internal fun Throwable.serverFailure(): ServerFailure {
    val chain = generateSequence(this) { it.cause }.take(100)
    return when {
        chain.any { it is ServerAuthException } -> ServerFailure.Credentials
        chain.any { it is ServerPasswordNeededException } -> ServerFailure.Password
        isCertificateFailure() -> ServerFailure.Certificate
        else -> {
            val code = codedError()?.code
            when {
                code == NETWORK_CODE -> ServerFailure.Network
                code != null -> ServerFailure.Technical(code)
                chain.any { it is HttpStatusException } -> ServerFailure.Technical("E90001")
                else -> ServerFailure.Technical("E90002")
            }
        }
    }
}

internal fun ServerFailure.text(): UiText = when (this) {
    ServerFailure.Network -> UiText.Resource(Res.string.nd_connection_error)
    ServerFailure.Certificate -> UiText.Resource(Res.string.nd_certificate_invalid)
    ServerFailure.Credentials -> UiText.Resource(Res.string.nd_bad_credentials)
    ServerFailure.Password -> UiText.Resource(Res.string.server_password_needed)
    is ServerFailure.Technical -> errorText(code)
}

private fun ServerFailure.icon(): ImageVector = when (this) {
    ServerFailure.Network -> Symbols.Outlined.CloudOff
    ServerFailure.Certificate -> Symbols.Outlined.Lock
    ServerFailure.Credentials, ServerFailure.Password -> Symbols.Outlined.AccountCircle
    is ServerFailure.Technical -> Symbols.Outlined.ErrorOutline
}

/** Opens the sign-in form on the server being browsed; null where no screen can show it. */
internal val LocalServerAccountEditor = compositionLocalOf<(() -> Unit)?> { null }

/** The server being browsed and the sheet that checks its certificate; null where no screen can show it. */
internal class ServerCertificateReview(val account: ServerAccount, val slot: ServerCertificateSlot)

internal val LocalServerCertificateReview = compositionLocalOf<ServerCertificateReview?> { null }

/** Opens the page of every source; null where no screen can. */
internal val LocalSourcesOpener = compositionLocalOf<(() -> Unit)?> { null }

/**
 * A server page that failed to load: what went wrong and Retry, with Edit account where the account form settles
 * it, or Check for a refused certificate: the sheet that shows it, and retries once the user trusts it.
 */
@Composable
internal fun ServerErrorNotice(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val failure = error.serverFailure()
    val edit = LocalServerAccountEditor.current.takeIf { failure == ServerFailure.Credentials || failure == ServerFailure.Password }
    val review = LocalServerCertificateReview.current.takeIf { failure == ServerFailure.Certificate }
    val trusted by ServerTrust.trusted.collectAsState()
    val changed = review != null && ServerTrust.endpointOf(review.account.baseUrl) in trusted
    var reviewing by remember { mutableStateOf(false) }
    PageNotice(
        icon = failure.icon(),
        title = stringResource(if (changed) Res.string.server_cert_changed_notice else Res.string.page_load_failed),
        detail = if (changed && review != null) {
            stringResource(Res.string.server_cert_changed_detail, review.account.name.ifBlank { review.account.kind.label })
        } else {
            failure.text().resolve()
        },
        modifier = modifier,
        secondary = PageNoticeAction(stringResource(Res.string.retry), Symbols.Default.Refresh, onRetry),
        primary = edit?.let { PageNoticeAction(stringResource(Res.string.nd_edit_account), Symbols.Default.Edit, it) }
            ?: review?.let { PageNoticeAction(stringResource(Res.string.server_cert_review)) { reviewing = true } },
        tertiary = LocalSourcesOpener.current?.takeIf { review != null }?.let { PageNoticeAction(stringResource(Res.string.home_all_sources), onClick = it) },
    )
    if (reviewing && review != null) {
        review.slot.Content(review.account, { reviewing = false }) {
            reviewing = false
            onRetry()
        }
    }
}
