package io.sonora.source.server

import kmphttp.KmpHttpClient
import kmphttp.create
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.seconds

/** Server biographies come as HTML (Last.fm's, with a "Read more" link): the plain text, without the link. */
internal fun plainBiography(html: String?): String? = html
    ?.replace(Regex("<a [^>]*>.*?</a>", RegexOption.IGNORE_CASE), "")
    ?.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
    ?.replace(Regex("<[^>]+>"), "")
    ?.replace("&amp;", "&")?.replace("&quot;", "\"")?.replace("&#39;", "'")?.replace("&lt;", "<")?.replace("&gt;", ">")
    ?.trim()
    ?.takeIf { it.length > 1 }

internal val serverJson = Json { ignoreUnknownKeys = true }

internal val serverHttp: KmpHttpClient by lazy { KmpHttpClient.create {
    defaultExecuteTimeout = 30.seconds
    interceptors += projectcommon.net.HostCredentials.interceptor
    interceptors += projectcommon.net.ByteRangeFragment.interceptor
} }

internal fun normalizeBaseUrl(input: String): String {
    val trimmed = input.trim().trimEnd('/')
    return if ("://" in trimmed) trimmed else "https://$trimmed"
}

@OptIn(kotlin.time.ExperimentalTime::class)
internal fun isoMillis(text: String): Long? = try {
    kotlin.time.Instant.parse(text).toEpochMilliseconds()
} catch (e: IllegalArgumentException) {
    null
}
