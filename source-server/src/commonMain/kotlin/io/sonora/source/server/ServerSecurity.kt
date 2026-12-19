package io.sonora.source.server

import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerPasswordNeededException
import kmphttp.toHttpUrlOrNull
import kotlinx.coroutines.CancellationException
import projectcommon.error.isCertificateFailure
import projectcommon.net.PresentedCertificate
import projectcommon.net.ServerTrust
import projectcommon.net.TrustedCertificate

/** What signing in needs from the user before it can go on. */
internal sealed interface SecurityQuestion {
    val account: ServerAccount

    /** [account] is reached over plain http outside the user's network. */
    data class Cleartext(override val account: ServerAccount) : SecurityQuestion

    /** The server presents a certificate the device refuses, or another than [known], the one the user trusted. */
    data class Certificate(override val account: ServerAccount, val presented: PresentedCertificate, val known: TrustedCertificate?) : SecurityQuestion

    /** The server takes only the password itself; [allowedHere] is false over plain http outside the user's network. */
    data class Password(override val account: ServerAccount, val allowedHere: Boolean) : SecurityQuestion
}

/** Plain http to a machine outside the user's own network. */
internal fun isPublicHttp(url: String): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return false
    return parsed.scheme == "http" && !isLocalNetworkHost(parsed.host)
}

internal fun ServerAccount.usesPublicHttp(): Boolean = isPublicHttp(baseUrl) || (autoLocal && isPublicHttp(localUrl))

/** The addresses a consent to plain http was given for: another address asks again. */
internal fun ServerAccount.cleartextKey(): String = baseUrl + "|" + (if (autoLocal) localUrl else "")

internal fun ServerAccount.withHttps(): ServerAccount =
    copy(baseUrl = httpsOf(baseUrl), localUrl = if (isPublicHttp(localUrl)) httpsOf(localUrl) else localUrl, cleartextSince = 0L)

private fun httpsOf(url: String): String = if (url.startsWith("http://", ignoreCase = true)) "https://" + url.substring("http://".length) else url

/** Whether [this] failure waits for the user's answer rather than for another address. */
internal fun Throwable.asksTheUser(): Boolean =
    generateSequence(this) { it.cause }.take(100).any { it is ServerPasswordNeededException || it is PlainPasswordRefusedException } || isCertificateFailure()

/** The question [error] comes down to, or null when it is a plain failure to show. */
internal suspend fun securityQuestion(account: ServerAccount, error: Throwable): SecurityQuestion? {
    val chain = generateSequence(error) { it.cause }.take(100)
    if (chain.any { it is ServerPasswordNeededException }) return SecurityQuestion.Password(account, allowedHere = true)
    if (chain.any { it is PlainPasswordRefusedException }) return SecurityQuestion.Password(account, allowedHere = false)
    if (!error.isCertificateFailure()) return null
    for (url in listOfNotNull(account.baseUrl, account.localUrl.takeIf { account.autoLocal })) {
        val presented = try {
            ServerTrust.presented(url) ?: continue
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error.addSuppressed(e)
            continue
        }
        val known = ServerTrust.trustedFor(url)
        if (presented.refused(known)) return SecurityQuestion.Certificate(account, presented, known)
    }
    return null
}

/** Whether a connection presenting [this] fails with [known] as the user's choice for its server. */
internal fun PresentedCertificate.refused(known: TrustedCertificate?): Boolean = when {
    known == null -> !valid
    known.sha256 == sha256 -> false
    else -> known.only || !valid
}

/** A certificate's SHA-256 as people compare it: upper-case bytes, eight to a line. */
internal fun fingerprintLines(sha256: String): String =
    sha256.uppercase().chunked(2).chunked(BYTES_PER_LINE).joinToString("\n") { it.joinToString(":") }

/** `host`, with its port unless it is https' own. */
internal fun endpointLabel(endpoint: String): String = endpoint.removeSuffix(":443")

private const val BYTES_PER_LINE = 8
