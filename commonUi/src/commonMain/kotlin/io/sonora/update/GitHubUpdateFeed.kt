package io.sonora.update

import io.ymusic.dynamicengine.verifyBundleSignature
import io.ymusic.remoteconfig.AppUpdate
import kmpcommon.log.Logger
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kmphttp.utf8String
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okio.use
import projectcommon.json.int
import projectcommon.json.long
import projectcommon.json.objectOrNull
import projectcommon.json.string
import projectcommon.json.stringOrNull

/**
 * The newest release on GitHub, from the update.json the release workflow attaches to it: under
 * [section], the first of [builds] it carries. Checked at start and every [CHECK_EVERY_MS] while the app runs, unless not [enabled].
 * With a [publicKey] (base64 X.509 SubjectPublicKeyInfo) a build is offered only when the feed carries
 * the update key's signature over [signedPrefix] and its name, the version code and its hash.
 */
class GitHubUpdateFeed(
    private val client: KmpHttpClient,
    private val section: String,
    private val builds: List<String>,
    private val signedPrefix: String,
    scope: CoroutineScope,
    private val logger: Logger?,
    private val publicKey: String = "",
    private val enabled: Boolean = true,
) {
    private val _latest = MutableStateFlow<AppUpdate?>(null)
    val latest: StateFlow<AppUpdate?> = _latest

    init {
        scope.launch {
            while (enabled) {
                try {
                    refresh()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    logger?.fork("update-feed")?.log(Logger.Level.WARN, "update check failed", error)
                }
                delay(CHECK_EVERY_MS)
            }
        }
    }

    /** Fetches the feed now; null when the latest release carries no build for this device. */
    suspend fun refresh(): AppUpdate? {
        if (!enabled) return null
        val update = withContext(Dispatchers.IO) {
            client.execute(RequestBuilder().url(FEED_URL).get().build()).use { response ->
                // A release published before the feed existed has no update.json.
                if (response.code == 404) return@use null
                if (!response.isSuccessful) throw HttpStatusException(response.code)
                parse(Json.parseToJsonElement(response.body.utf8String()).jsonObject)
            }
        }
        _latest.value = update
        return update
    }

    private fun parse(json: JsonObject): AppUpdate? {
        val published = json.objectOrNull(section) ?: return null
        val name = builds.firstOrNull { published.objectOrNull(it) != null } ?: return null
        val build = published.objectOrNull(name) ?: return null
        val url = build.string("url")
        check(url.startsWith(RELEASE_FILES)) { "update feed: the $name build is not one of this repository's release files" }
        val versionCode = json.int("versionCode")
        val sha256 = build.string("sha256").lowercase()
        val signature = build.stringOrNull("signature").orEmpty()
        check(publicKey.isBlank() || verifyBundleSignature(publicKey, "$signedPrefix$name", versionCode.toLong(), sha256, signature)) {
            "update feed: the $name build of $versionCode is not signed with the update key"
        }
        return AppUpdate(
            versionCode = versionCode,
            versionName = json.string("versionName"),
            notes = json.stringOrNull("notes").orEmpty(),
            url = url,
            size = build.long("size"),
            sha256 = sha256,
            signature = signature,
            changelogUrl = json.stringOrNull("changelogUrl"),
            downloadPage = json.stringOrNull("downloadPage") ?: DOWNLOAD_PAGE,
        )
    }

    companion object {
        const val DOWNLOAD_PAGE = "https://github.com/Spippolo-82/Sonora/releases/latest"
        private const val FEED_URL = "$DOWNLOAD_PAGE/download/update.json"
        private const val RELEASE_FILES = "https://github.com/Spippolo-82/Sonora/releases/download/"
        private const val CHECK_EVERY_MS = 6 * 60 * 60 * 1000L
    }
}
