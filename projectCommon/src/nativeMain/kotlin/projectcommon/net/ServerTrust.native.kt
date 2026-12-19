package projectcommon.net

import kmphttp.KmpHttpClient
import kmphttp.create

internal actual fun installPlatformTrust() {}

internal actual fun rootHttpClient(): KmpHttpClient = KmpHttpClient.create {}

internal actual suspend fun presentedCertificate(host: String, port: Int): PresentedCertificate =
    throw UnsupportedOperationException("a server's certificate is read on the JVM targets only")
