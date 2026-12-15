package io.ymusic.ui

import androidx.compose.runtime.Composable
import io.sonora.core.spi.SCROBBLE_AUTH_CODE
import io.sonora.ui.widgets.ShelfNotice
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.lb_failed
import io.ymusic.ui.resources.lb_reconnect
import io.ymusic.ui.resources.lb_token_refused
import io.ymusic.ui.resources.lb_token_refused_hint
import io.ymusic.ui.resources.nd_retry
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/**
 * What a ListenBrainz shelf shows in place of its cards: a refused token with a way to sign in again, a failure as a
 * category or [fallbackCode] with a retry, or with no [error] why there is nothing yet.
 */
@Composable
internal fun LbShelfNotice(
    error: Throwable?,
    fallbackCode: String,
    none: StringResource,
    noneHint: StringResource,
    onRetry: () -> Unit,
    onReconnect: () -> Unit,
) {
    val code = error?.errorCode()
    when {
        error == null -> ShelfNotice(Symbols.Outlined.Schedule, stringResource(none), stringResource(noneHint))
        code == SCROBBLE_AUTH_CODE -> ShelfNotice(
            Symbols.Outlined.Lock,
            stringResource(Res.string.lb_token_refused),
            stringResource(Res.string.lb_token_refused_hint),
            stringResource(Res.string.lb_reconnect),
            onReconnect,
        )
        else -> ShelfNotice(
            Symbols.Outlined.ErrorOutline,
            stringResource(Res.string.lb_failed),
            errorMessage(code ?: fallbackCode),
            stringResource(Res.string.nd_retry),
            onRetry,
        )
    }
}
