package io.sonora.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.spi.server.ServerAuthException
import io.sonora.ui.widgets.PageNotice
import io.sonora.ui.widgets.PageNoticeAction
import io.ymusic.ui.UiText
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resolve
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_bad_credentials
import io.ymusic.ui.resources.nd_certificate_invalid
import io.ymusic.ui.resources.nd_connection_error
import io.ymusic.ui.resources.nd_edit_account
import io.ymusic.ui.resources.page_load_failed
import io.ymusic.ui.resources.retry
import kmphttp.HttpStatusException
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.NETWORK_CODE
import projectcommon.error.codedError
import projectcommon.error.isCertificateFailure

/** What a music server's failure is to the user: something to fix (network, certificate, credentials) or a code to report. */
internal sealed interface ServerFailure {
    data object Network : ServerFailure
    data object Certificate : ServerFailure
    data object Credentials : ServerFailure
    data class Technical(val code: String) : ServerFailure
}

internal fun Throwable.serverFailure(): ServerFailure {
    val chain = generateSequence(this) { it.cause }.take(100)
    return when {
        chain.any { it is ServerAuthException } -> ServerFailure.Credentials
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
    is ServerFailure.Technical -> errorText(code)
}

private fun ServerFailure.icon(): ImageVector = when (this) {
    ServerFailure.Network -> Symbols.Outlined.CloudOff
    ServerFailure.Certificate -> Symbols.Outlined.Lock
    ServerFailure.Credentials -> Symbols.Outlined.AccountCircle
    is ServerFailure.Technical -> Symbols.Outlined.ErrorOutline
}

/** Opens the sign-in form on the server being browsed; null where no screen can show it. */
internal val LocalServerAccountEditor = compositionLocalOf<(() -> Unit)?> { null }

/** A server page that failed to load: what went wrong, Retry and, for refused credentials, Edit account. */
@Composable
internal fun ServerErrorNotice(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val failure = error.serverFailure()
    val edit = LocalServerAccountEditor.current.takeIf { failure == ServerFailure.Credentials }
    PageNotice(
        icon = failure.icon(),
        title = stringResource(Res.string.page_load_failed),
        detail = failure.text().resolve(),
        modifier = modifier,
        secondary = PageNoticeAction(stringResource(Res.string.retry), Symbols.Default.Refresh, onRetry),
        primary = edit?.let { PageNoticeAction(stringResource(Res.string.nd_edit_account), Symbols.Default.Edit, it) },
    )
}
