package io.ymusic.ui.server

import io.ymusic.ui.lenientJson
import io.ymusic.ui.mediaHttp
import kmphttp.HttpStatusException
import kmphttp.RequestBuilder
import kmphttp.toHttpUrlOrNull
import kmphttp.utf8String
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okio.use
import projectcommon.json.objectOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull

/** An artist's Wikipedia summary: the opening paragraphs, the page to read more, its picture. */
data class WikiSummary(val extract: String, val pageUrl: String?, val imageUrl: String?)

/**
 * Looks an artist up on Wikipedia in the app's language, then in English: the page named after the artist, or
 * the first music-related search hit when that name is ambiguous.
 */
object ArtistWiki {
    private val cache = HashMap<String, WikiSummary?>()

    suspend fun summary(name: String, language: String): WikiSummary? {
        val key = "$language|$name"
        if (key in cache) return cache[key]
        val languages = listOf(language.lowercase().takeIf { it.length == 2 } ?: "en", "en").distinct()
        val found = languages.firstNotNullOfOrNull { lang -> lookup(name, lang) }
        cache[key] = found
        return found
    }

    private suspend fun lookup(name: String, lang: String): WikiSummary? {
        pageSummary(name, lang)?.let { return it }
        val hint = if (lang == "it") "musica" else "music"
        val hits = get("https://$lang.wikipedia.org/w/rest.php/v1/search/page", mapOf("q" to "$name $hint", "limit" to "3"))
            ?.objects("pages").orEmpty()
        val hit = hits.firstOrNull { it.stringOrNull("title")?.contains(name, ignoreCase = true) == true } ?: return null
        return pageSummary(hit.stringOrNull("key") ?: return null, lang)
    }

    /** The page's summary, or null for a missing page or a disambiguation one. */
    private suspend fun pageSummary(title: String, lang: String): WikiSummary? {
        val json = get("https://$lang.wikipedia.org/api/rest_v1/page/summary/${title.replace(' ', '_')}", mapOf("redirect" to "true"))
            ?: return null
        if (json.stringOrNull("type") != "standard") return null
        val extract = json.stringOrNull("extract")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return WikiSummary(
            extract = extract,
            pageUrl = json.objectOrNull("content_urls")?.objectOrNull("mobile")?.stringOrNull("page"),
            imageUrl = json.objectOrNull("thumbnail")?.stringOrNull("source"),
        )
    }

    private suspend fun get(url: String, query: Map<String, String>): JsonObject? {
        val builder = requireNotNull(url.toHttpUrlOrNull()) { "not a url: $url" }.newBuilder()
        query.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        val request = RequestBuilder().url(builder.build())
            .header("User-Agent", "Sonora/1.0 (music player)")
            .header("Accept", "application/json")
            .get()
            .build()
        val (code, text) = withContext(Dispatchers.IO) { mediaHttp.execute(request).use { it.code to it.body.utf8String() } }
        if (code == 404) return null
        if (code !in 200..299) throw HttpStatusException(code)
        return lenientJson.parseToJsonElement(text) as? JsonObject
    }
}
