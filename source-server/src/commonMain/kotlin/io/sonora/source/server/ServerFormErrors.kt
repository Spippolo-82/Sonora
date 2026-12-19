package io.sonora.source.server

import io.sonora.core.spi.server.ServerAuthException
import io.sonora.source.server.resources.Res
import io.sonora.source.server.resources.nd_bad_credentials
import io.sonora.source.server.resources.nd_certificate_invalid
import io.sonora.source.server.resources.nd_connection_error
import io.sonora.source.server.resources.server_error_code
import io.sonora.source.server.resources.server_plain_password_refused
import kmphttp.HttpStatusException
import org.jetbrains.compose.resources.getString
import projectcommon.error.NETWORK_CODE
import projectcommon.error.codedError
import projectcommon.error.isCertificateFailure

/** Why signing in failed, in the words the form shows: the network, the certificate, the credentials, or a code to report. */
internal suspend fun signInErrorText(error: Throwable): String {
    val chain = generateSequence(error) { it.cause }.take(100)
    if (chain.any { it is ServerAuthException }) return getString(Res.string.nd_bad_credentials)
    if (error.isCertificateFailure()) return getString(Res.string.nd_certificate_invalid)
    if (chain.any { it is PlainPasswordRefusedException }) return getString(Res.string.server_plain_password_refused)
    val code = error.codedError()?.code
    return when {
        code == NETWORK_CODE -> getString(Res.string.nd_connection_error)
        code != null -> getString(Res.string.server_error_code, code)
        chain.any { it is HttpStatusException } -> getString(Res.string.server_error_code, "E90011")
        else -> getString(Res.string.server_error_code, "E90012")
    }
}
