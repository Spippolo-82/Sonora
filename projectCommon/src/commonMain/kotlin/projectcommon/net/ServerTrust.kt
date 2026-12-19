package projectcommon.net

import kmphttp.KmpHttpClient
import kmphttp.toHttpUrlOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * A certificate the user trusts for the server at [endpoint] (`host:port`). With [only], no other certificate
 * is accepted there, however valid; one the device does not recognize is always the only one. [valid] is
 * the device's verdict when it was trusted.
 */
data class TrustedCertificate(
    val endpoint: String,
    val sha256: String,
    val only: Boolean,
    val selfSigned: Boolean,
    val valid: Boolean,
    val issuer: String,
    val notAfterMs: Long,
    val trustedAtMs: Long,
)

/** What the server at [endpoint] presents. [valid] is the device's own verdict: a known issuer, in date, for this host. */
data class PresentedCertificate(
    val endpoint: String,
    val sha256: String,
    val issuer: String,
    val selfSigned: Boolean,
    val valid: Boolean,
    val notAfterMs: Long,
)

/**
 * The certificates the user chose to trust, one per server: every HTTPS connection of the app accepts
 * a server's trusted certificate where the device would refuse it, and refuses any other where the user
 * asked for that one only.
 */
object ServerTrust {
    private val state = MutableStateFlow<Map<String, TrustedCertificate>>(emptyMap())

    val trusted: StateFlow<Map<String, TrustedCertificate>> = state.asStateFlow()

    /** Starts from [saved] and routes the platform's own HTTPS connections through the same choices. */
    fun install(saved: List<TrustedCertificate>) {
        state.value = saved.associateBy { it.endpoint }
        installPlatformTrust()
    }

    fun endpoint(host: String, port: Int): String = host.lowercase() + ":" + (if (port > 0) port else HTTPS_PORT)

    /** [url]'s `host:port`, or null when it is not an https address. */
    fun endpointOf(url: String): String? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        return if (parsed.scheme == "https") endpoint(parsed.host, parsed.port) else null
    }

    fun trustedFor(url: String): TrustedCertificate? = endpointOf(url)?.let(::rule)

    @OptIn(ExperimentalTime::class)
    fun trust(certificate: PresentedCertificate, only: Boolean) {
        val entry = TrustedCertificate(
            endpoint = certificate.endpoint,
            sha256 = certificate.sha256,
            only = only || !certificate.valid,
            selfSigned = certificate.selfSigned,
            valid = certificate.valid,
            issuer = certificate.issuer,
            notAfterMs = certificate.notAfterMs,
            trustedAtMs = Clock.System.now().toEpochMilliseconds(),
        )
        state.update { it + (entry.endpoint to entry) }
    }

    fun forget(endpoint: String) = state.update { it - endpoint }

    /** The certificate [url]'s server presents now, or null when [url] is not https; nothing but the handshake is sent. */
    suspend fun presented(url: String): PresentedCertificate? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "https") return null
        return presentedCertificate(parsed.host, parsed.port)
    }

    internal fun rule(endpoint: String): TrustedCertificate? = state.value[endpoint]

    internal fun trustsSomewhere(sha256: String): Boolean = state.value.values.any { it.sha256 == sha256 }

    private const val HTTPS_PORT = 443
}

internal expect fun installPlatformTrust()

/** The client every other derives from, with the user's certificate choices where the platform can apply them. */
internal expect fun rootHttpClient(): KmpHttpClient

internal expect suspend fun presentedCertificate(host: String, port: Int): PresentedCertificate
