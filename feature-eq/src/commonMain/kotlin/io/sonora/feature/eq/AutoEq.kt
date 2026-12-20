package io.sonora.feature.eq

import io.sonora.core.spi.eq.EqCurve
import io.sonora.core.spi.eq.EqFilter
import io.sonora.core.spi.eq.EqFilterType
import io.sonora.core.spi.eq.HeadphoneMatch
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kmphttp.utf8String
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** The headphone corrections of the AutoEq project: its list, kept in [dir] for a week, and one model's bands. */
internal class AutoEq(private val http: KmpHttpClient, private val fileSystem: FileSystem, private val dir: Path) {
    private val loading = Mutex()
    private var index: List<HeadphoneMatch>? = null

    suspend fun search(query: String): List<HeadphoneMatch> {
        val words = query.lowercase().split(' ', '-', '_').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val joined = words.joinToString("")
        return index().asSequence()
            .mapNotNull { match ->
                val name = match.name.lowercase()
                val compact = name.filter { it.isLetterOrDigit() }
                when {
                    words.all { it in name } -> match to 0
                    joined in compact -> match to 1
                    else -> null
                }
            }
            .sortedWith(compareBy({ it.second }, { it.first.name.length }, { sourceRank(it.first.source) }, { it.first.name }))
            .map { it.first }
            .take(MAX_RESULTS)
            .toList()
    }

    suspend fun curve(match: HeadphoneMatch): EqCurve {
        val file = match.path.substringAfterLast('/')
        return parseParametricEq(get("$BASE/${match.path}/$file%20ParametricEQ.txt"))
    }

    private suspend fun index(): List<HeadphoneMatch> = loading.withLock {
        index ?: parseIndex(indexText()).also { index = it }
    }

    @OptIn(ExperimentalTime::class)
    private suspend fun indexText(): String {
        val file = dir / "index.md"
        val kept = withContext(Dispatchers.IO) {
            fileSystem.metadataOrNull(file)?.lastModifiedAtMillis?.let { stamp ->
                fileSystem.read(file) { readUtf8() } to (Clock.System.now().toEpochMilliseconds() - stamp < KEEP_MS)
            }
        }
        if (kept != null && kept.second) return kept.first
        val fresh = try {
            get("$BASE/INDEX.md")
        } catch (e: IOException) {
            // Offline with last week's list: the models are still found, and a pick fails on its own download.
            return kept?.first ?: throw e
        }
        withContext(Dispatchers.IO) {
            fileSystem.createDirectories(dir)
            fileSystem.write(file) { writeUtf8(fresh) }
        }
        return fresh
    }

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        http.execute(RequestBuilder().url(url).get().build()).use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            response.body.utf8String()
        }
    }

    private companion object {
        const val BASE = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"
        const val KEEP_MS = 7 * 24 * 3600 * 1000L
        const val MAX_RESULTS = 40
        val PREFERRED = listOf("oratory1990", "crinacle", "Rtings")

        fun sourceRank(source: String): Int = PREFERRED.indexOf(source).let { if (it < 0) PREFERRED.size else it }
    }
}

/** The models of AutoEq's `INDEX.md`: `- [Name](./source/rig form/Name) by source on rig`. */
internal fun parseIndex(text: String): List<HeadphoneMatch> = text.lineSequence().mapNotNull { line ->
    if (!line.startsWith("- [")) return@mapNotNull null
    val nameEnd = line.indexOf("](./")
    val pathEnd = line.indexOf(") by ", nameEnd)
    if (nameEnd < 0 || pathEnd < 0) return@mapNotNull null
    val path = line.substring(nameEnd + 4, pathEnd)
    val folder = path.split('/').getOrNull(1).orEmpty().lowercase()
    val form = when {
        "over-ear" in folder -> "over-ear"
        "in-ear" in folder -> "in-ear"
        "earbud" in folder -> "earbud"
        else -> ""
    }
    HeadphoneMatch(
        name = line.substring(3, nameEnd),
        source = line.substring(pathEnd + 5).substringBefore(" on ").trim(),
        form = form,
        path = path.replace(" ", "%20"),
    )
}.toList()

/** AutoEq's `ParametricEQ.txt`: `Preamp: -6.3 dB`, then `Filter 1: ON PK Fc 105 Hz Gain 6.5 dB Q 0.70`. */
internal fun parseParametricEq(text: String): EqCurve {
    var preamp = 0f
    val filters = ArrayList<EqFilter>()
    for (line in text.lineSequence()) {
        val words = line.trim().split(Regex("\\s+"))
        if (words.firstOrNull() == "Preamp:") {
            preamp = words.getOrNull(1)?.toFloatOrNull() ?: 0f
            continue
        }
        if (words.firstOrNull() != "Filter" || words.getOrNull(2) != "ON") continue
        val type = when (words.getOrNull(3)) {
            "PK" -> EqFilterType.Peak
            "LSC", "LS" -> EqFilterType.LowShelf
            "HSC", "HS" -> EqFilterType.HighShelf
            else -> continue
        }
        fun after(word: String) = words.indexOf(word).takeIf { it >= 0 }?.let { words.getOrNull(it + 1)?.toFloatOrNull() }
        filters += EqFilter(type, after("Fc") ?: continue, after("Gain") ?: 0f, after("Q") ?: 0.7f)
    }
    if (filters.isEmpty()) throw IOException("the correction holds no band")
    return EqCurve(filters.take(EqCurve.MAX_FILTERS), preamp)
}
