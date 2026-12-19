package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.feature.connect.resources.Res
import io.sonora.feature.connect.resources.connect_error_busy
import io.sonora.feature.connect.resources.connect_error_nothing
import io.sonora.feature.connect.resources.connect_error_offline
import io.sonora.feature.connect.resources.connect_error_outdated
import io.sonora.feature.connect.resources.connect_error_refused
import io.sonora.feature.connect.resources.error_generic
import org.jetbrains.compose.resources.getString

/** The code a technical Connect failure shows; the transport logs the detail where it failed. */
private const val CONNECT_FAILED = "E93001"

internal suspend fun errorText(e: ConnectException): String = when (e.reason) {
    ConnectException.Reason.Offline -> getString(Res.string.connect_error_offline)
    ConnectException.Reason.NotPaired -> getString(Res.string.connect_error_refused)
    ConnectException.Reason.NothingToPlay -> getString(Res.string.connect_error_nothing)
    ConnectException.Reason.Refused -> getString(Res.string.connect_error_refused)
    ConnectException.Reason.Busy -> getString(Res.string.connect_error_busy)
    ConnectException.Reason.Outdated -> getString(Res.string.connect_error_outdated)
    ConnectException.Reason.Failed -> getString(Res.string.error_generic, CONNECT_FAILED)
}
