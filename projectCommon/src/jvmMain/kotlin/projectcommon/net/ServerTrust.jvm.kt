package projectcommon.net

import kmphttp.KmpHttpClient
import kmphttp.OkKmpHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.internal.tls.OkHostnameVerifier
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal

internal actual fun installPlatformTrust() {
    HttpsURLConnection.setDefaultSSLSocketFactory(UserTrust.socketFactory)
    HttpsURLConnection.setDefaultHostnameVerifier(UserTrust.verifier)
}

internal actual fun rootHttpClient(): KmpHttpClient = OkKmpHttpClient.Builder(
    OkHttpClient.Builder().sslSocketFactory(UserTrust.socketFactory, UserTrust.manager).hostnameVerifier(UserTrust.verifier),
).build()

internal actual suspend fun presentedCertificate(host: String, port: Int): PresentedCertificate = withContext(Dispatchers.IO) {
    val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(Unchecked), null) }
    val chain = Socket().use { raw ->
        raw.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS)
        raw.soTimeout = PROBE_TIMEOUT_MS
        (context.socketFactory.createSocket(raw, host, port, true) as SSLSocket).use { tls ->
            tls.startHandshake()
            tls.session.peerCertificates.filterIsInstance<X509Certificate>()
        }
    }
    val leaf = chain.firstOrNull() ?: throw SSLPeerUnverifiedException("$host:$port presented no certificate")
    PresentedCertificate(
        endpoint = ServerTrust.endpoint(host, port),
        sha256 = leaf.fingerprint(),
        issuer = leaf.issuerX500Principal.shortName(),
        selfSigned = leaf.subjectX500Principal == leaf.issuerX500Principal,
        valid = UserTrust.deviceAccepts(chain, host),
        notAfterMs = leaf.notAfter.time,
    )
}

/** Accepts anything: only for [presentedCertificate], whose connection carries the handshake and nothing else. */
private object Unchecked : X509TrustManager {
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

internal object UserTrust {
    private val system: X509TrustManager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        .apply { init(null as KeyStore?) }
        .trustManagers.filterIsInstance<X509TrustManager>().first()
    private val hostAware = system as? X509ExtendedTrustManager

    val manager: X509TrustManager = object : X509ExtendedTrustManager() {
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
            check(chain, null) { system.checkServerTrusted(chain, authType) }

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket) =
            check(chain, endpointOf(socket)) { hostAware?.checkServerTrusted(chain, authType, socket) ?: system.checkServerTrusted(chain, authType) }

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine) =
            check(chain, endpointOf(engine)) { hostAware?.checkServerTrusted(chain, authType, engine) ?: system.checkServerTrusted(chain, authType) }

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = system.checkClientTrusted(chain, authType)

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket) =
            hostAware?.checkClientTrusted(chain, authType, socket) ?: system.checkClientTrusted(chain, authType)

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine) =
            hostAware?.checkClientTrusted(chain, authType, engine) ?: system.checkClientTrusted(chain, authType)

        override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
    }

    val verifier = HostnameVerifier { host, session ->
        val chain = try {
            session.peerCertificates.filterIsInstance<X509Certificate>()
        } catch (e: SSLPeerUnverifiedException) {
            return@HostnameVerifier false
        }
        val print = chain.firstOrNull()?.fingerprint() ?: return@HostnameVerifier false
        val rule = ServerTrust.rule(ServerTrust.endpoint(host, session.peerPort))
        when {
            rule != null && rule.sha256 == print -> true
            rule != null && rule.only -> false
            // Trusted for another server only: here it has to stand on its own.
            ServerTrust.trustsSomewhere(print) -> deviceAccepts(chain, host)
            else -> OkHostnameVerifier.verify(host, session)
        }
    }

    val socketFactory: SSLSocketFactory = SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(manager), null) }.socketFactory

    fun deviceAccepts(chain: List<X509Certificate>, host: String): Boolean {
        val leaf = chain.firstOrNull() ?: return false
        try {
            system.checkServerTrusted(chain.toTypedArray(), if (leaf.publicKey.algorithm == "EC") "ECDHE_ECDSA" else "ECDHE_RSA")
        } catch (e: CertificateException) {
            return false
        }
        return OkHostnameVerifier.verify(host, leaf)
    }

    /** Without the server's name the verdict on a trusted certificate is left to [verifier], which always has it. */
    private inline fun check(chain: Array<X509Certificate>, endpoint: String?, device: () -> Unit) {
        val print = chain.firstOrNull()?.fingerprint() ?: throw CertificateException("no certificate presented")
        if (endpoint == null) {
            if (!ServerTrust.trustsSomewhere(print)) device()
            return
        }
        val rule = ServerTrust.rule(endpoint)
        if (rule?.sha256 == print) return
        if (rule?.only == true) throw CertificateException("the certificate of $endpoint is not the one the user trusts")
        device()
    }

    private fun endpointOf(socket: Socket): String? {
        val host = try {
            (socket as? SSLSocket)?.handshakeSession?.peerHost
        } catch (e: UnsupportedOperationException) {
            null
        }
        return host?.let { ServerTrust.endpoint(it, socket.port) }
    }

    private fun endpointOf(engine: SSLEngine): String? = engine.peerHost?.let { ServerTrust.endpoint(it, engine.peerPort) }
}

private fun X509Certificate.fingerprint(): String =
    MessageDigest.getInstance("SHA-256").digest(encoded).joinToString("") { "%02x".format(it) }

/** The issuer as a person names it: its organization, else its common name. */
private fun X500Principal.shortName(): String {
    val name = getName(X500Principal.RFC2253)
    fun part(key: String): String? =
        Regex("(?:^|,)$key=((?:\\\\.|[^,\\\\])+)").find(name)?.groupValues?.get(1)?.replace(Regex("\\\\(.)"), "$1")
    return part("O") ?: part("CN") ?: name
}

private const val PROBE_TIMEOUT_MS = 10_000
