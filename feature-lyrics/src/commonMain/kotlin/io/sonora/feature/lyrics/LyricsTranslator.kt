package io.sonora.feature.lyrics

import io.sonora.core.model.Lyrics
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.MediaTypeX.toMediaType
import kmphttp.RequestBodyX.toRequestBody
import kmphttp.RequestBuilder
import kmphttp.create
import kmphttp.utf8String
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okio.use
import kotlin.time.Duration.Companion.seconds

/** Lyrics lines in [language]; [lines] matches the original line for line, blank where nothing was sung. */
internal data class LyricsTranslation(val lines: List<String>, val sourceLanguage: String?, val language: String)

/** Translates lyrics with Google Translate's keyless web endpoint. */
internal class LyricsTranslator(private val http: KmpHttpClient = sharedClient) {
    /** Null when the lyrics are already in [language]. */
    suspend fun translate(lyrics: Lyrics, language: String): LyricsTranslation? {
        val key = lyrics.lines.joinToString("\n") { it.text } to language
        cache[key]?.let { return it.takeIf { t -> t.sourceLanguage != language } }
        val sung = lyrics.lines.withIndex().filter { it.value.text.isNotBlank() }
        val translated = arrayOfNulls<String>(lyrics.lines.size)
        var source: String? = null
        for (chunk in chunks(sung.map { it.index to it.value.text })) {
            val (texts, detected) = request(chunk.map { it.second }, language)
            source = source ?: detected
            if (texts.size == chunk.size) {
                chunk.forEachIndexed { i, (index, _) -> translated[index] = texts[i] }
            } else {
                chunk.forEach { (index, text) -> translated[index] = request(listOf(text), language).first.joinToString(" ") }
            }
        }
        val result = LyricsTranslation(translated.map { it.orEmpty() }, source, language)
        cache[key] = result
        if (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
        return result.takeIf { source?.substringBefore('-') != language.substringBefore('-') }
    }

    private fun chunks(lines: List<Pair<Int, String>>): List<List<Pair<Int, String>>> {
        val out = mutableListOf<MutableList<Pair<Int, String>>>()
        var size = 0
        for (line in lines) {
            if (out.isEmpty() || size + line.second.length > CHUNK_CHARS) {
                out += mutableListOf<Pair<Int, String>>()
                size = 0
            }
            out.last() += line
            size += line.second.length + 1
        }
        return out
    }

    /** The translated lines of one request, and the language Google detected. */
    private suspend fun request(lines: List<String>, language: String): Pair<List<String>, String?> {
        val body = "q=" + formEncode(lines.joinToString("\n"))
        val request = RequestBuilder()
            .url("$ENDPOINT?client=gtx&sl=auto&tl=${formEncode(language)}&dt=t")
            .post(body.toRequestBody("application/x-www-form-urlencoded;charset=UTF-8".toMediaType()))
            .build()
        val (code, text) = withContext(Dispatchers.IO) { http.execute(request).use { it.code to it.body.utf8String() } }
        if (code !in 200..299) throw HttpStatusException(code)
        val root = Json.parseToJsonElement(text) as? JsonArray ?: return emptyList<String>() to null
        val joined = (root.getOrNull(0) as? JsonArray).orEmpty().joinToString("") { segment ->
            ((segment as? JsonArray)?.getOrNull(0) as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
        }
        val detected = (root.getOrNull(2) as? JsonPrimitive)?.takeIf { it.isString }?.content
        return joined.split('\n').map { it.trim() } to detected
    }

    private companion object {
        const val ENDPOINT = "https://translate.googleapis.com/translate_a/single"
        const val CHUNK_CHARS = 3_000
        const val CACHE_SIZE = 32

        val sharedClient: KmpHttpClient by lazy { KmpHttpClient.create { defaultExecuteTimeout = 20.seconds } }
        val cache = LinkedHashMap<Pair<String, String>, LyricsTranslation>()

        fun formEncode(value: String): String = buildString {
            value.encodeToByteArray().forEach { byte ->
                val c = byte.toInt() and 0xff
                when {
                    c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c == '-'.code || c == '.'.code ||
                        c == '_'.code || c == '~'.code -> append(c.toChar())
                    else -> append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
                }
            }
        }
    }
}
