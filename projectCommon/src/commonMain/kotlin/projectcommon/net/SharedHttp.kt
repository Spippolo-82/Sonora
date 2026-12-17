package projectcommon.net

import kmphttp.KmpHttpClient
import kmphttp.create

/**
 * The process's one HTTP root: every client of the app derives from it, so they all share one
 * connection pool, dispatcher and TLS session cache. On the JVM a separate `KmpHttpClient.create {}`
 * is a separate OkHttp pool and thread pool that idles for minutes after its last call.
 */
object SharedHttp {
    private val root: KmpHttpClient by lazy { KmpHttpClient.create {} }

    /** A client on the shared pool; [configure] sets what `KmpHttpClient.create {}` would. */
    fun client(configure: KmpHttpClient.BaseBuilder<*>.() -> Unit): KmpHttpClient =
        root.newBuilder().apply(configure).build()
}
