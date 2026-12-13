package projectcommon.net

import kmphttp.AsyncInterceptor

/**
 * A picture embedded in a remote music file, addressed as the file's URL with `#sonora-bytes=<offset>-<length>`:
 * the fragment is never sent, so this turns it into a Range request, which the image cache still keys by the whole URL.
 */
object ByteRangeFragment {
    private const val PREFIX = "sonora-bytes="

    fun url(fileUrl: String, offset: Long, length: Int): String = "$fileUrl#$PREFIX$offset-$length"

    val interceptor: AsyncInterceptor = AsyncInterceptor { chain ->
        val request = chain.request
        val fragment = request.url.fragment?.takeIf { it.startsWith(PREFIX) }
        val range = fragment?.removePrefix(PREFIX)?.split('-')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 }
        if (range == null) {
            chain.proceed(request)
        } else {
            val (offset, length) = range
            chain.proceed(request.newBuilder().header("Range", "bytes=$offset-${offset + length - 1}").build())
        }
    }
}
