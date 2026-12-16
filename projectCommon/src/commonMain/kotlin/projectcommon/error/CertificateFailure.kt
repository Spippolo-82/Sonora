package projectcommon.error

import kmphttp.SslException

/**
 * True when a TLS connection failed because the peer's certificate was refused (untrusted, expired, for another
 * host): the one transport failure the user fixes on the server, not by retrying. Other [SslException]s (a
 * handshake cut off) stay plain network failures.
 */
fun Throwable.isCertificateFailure(): Boolean {
    val chain = generateSequence(this) { it.cause }.take(100).toList()
    if (chain.none { it is SslException }) return false
    return chain.any { t ->
        val name = t::class.simpleName.orEmpty()
        val message = t.message.orEmpty().lowercase()
        "Certificate" in name || "PeerUnverified" in name || "certificate" in message || "pkix" in message ||
            "trust anchor" in message || "hostname" in message
    }
}
