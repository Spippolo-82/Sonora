package projectcommon.net

import kmphttp.AsyncInterceptor
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.concurrent.Volatile
import kotlin.io.encoding.Base64

/**
 * The Authorization header for every address under a registered prefix, so stream, cover and download
 * URLs of a source that signs in with HTTP Basic carry no password: every HTTP client of the app adds it.
 */
object HostCredentials {
    private val lock = SynchronizedObject()

    @Volatile
    private var byPrefix: Map<String, String> = emptyMap()

    fun putBasic(prefix: String, user: String, password: String) {
        put(prefix, "Basic " + Base64.encode("$user:$password".encodeToByteArray()))
    }

    fun put(prefix: String, authorization: String) {
        val key = prefix.trimEnd('/') + "/"
        synchronizedUpdate { it + (key to authorization) }
    }

    fun remove(prefix: String) {
        val key = prefix.trimEnd('/') + "/"
        synchronizedUpdate { it - key }
    }

    /** The header for [url], or null when no prefix covers it. */
    fun authorizationFor(url: String): String? {
        val all = byPrefix
        if (all.isEmpty()) return null
        return all.entries.filter { url.startsWith(it.key) }.maxByOrNull { it.key.length }?.value
    }

    private inline fun synchronizedUpdate(change: (Map<String, String>) -> Map<String, String>) {
        synchronized(lock) { byPrefix = change(byPrefix) }
    }

    /** Adds the header to requests that carry none. */
    val interceptor: AsyncInterceptor = AsyncInterceptor { chain ->
        val request = chain.request
        val auth = if (request.headers["Authorization"] == null) authorizationFor(request.url.toString()) else null
        chain.proceed(if (auth == null) request else request.newBuilder().header("Authorization", auth).build())
    }
}
