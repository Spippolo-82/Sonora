package io.ymusic.ui.scrobble

import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.server.serverJson
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.longOrNull
import projectcommon.json.stringOrNull
import kotlin.time.Clock

enum class ScrobbleService(val id: String, val label: String) {
    LastFm("lastfm", "Last.fm"),
    LibreFm("librefm", "Libre.fm"),
    ListenBrainz("listenbrainz", "ListenBrainz"),
}

/** A connected account: [secret] is the session key (Last.fm, Libre.fm) or the user token (ListenBrainz). */
data class ScrobbleAccount(
    val service: ScrobbleService,
    val user: String,
    val secret: String,
    val apiKey: String? = null,
    val apiSecret: String? = null,
)

/**
 * Sends what plays to the user's Last.fm, Libre.fm and ListenBrainz accounts: "now playing" when a song starts,
 * and a listen once it has played for half its length or four minutes, songs over 30 s only. Listens wait in a
 * queue kept in the settings until their service takes them, so none are lost offline. Podcast episodes and live
 * streams are left out, and YouTube videos where the user turned them off.
 */
class Scrobbling(
    private val player: Player,
    private val settings: SettingsStore,
    scope: CoroutineScope,
    log: Logger?,
    private val isEpisode: (String) -> Boolean,
) {
    private val log = log?.fork("scrobbling")
    private val scope = scope

    val accounts: Flow<Map<ScrobbleService, ScrobbleAccount>> = settings.string(ACCOUNTS, "").map(::parseAccounts)
    val youtube: StateFlow<Boolean> = settings.boolean(YOUTUBE, true)

    /** Services whose sign-in the service turned down since it was made. */
    private val expiredState = MutableStateFlow<Set<ScrobbleService>>(emptySet())
    val expired: StateFlow<Set<ScrobbleService>> = expiredState

    private val storeLock = Mutex()
    private val flushLocks = ScrobbleService.entries.associateWith { Mutex() }

    init {
        scope.launch {
            combine(accounts, youtube, player.queue.map { it.currentItem }.distinctUntilChanged()) { accounts, youtube, item ->
                if (accounts.isEmpty() || item == null) null else Triple(accounts, youtube, item)
            }.collectLatest { playing -> playing?.let { (accounts, youtube, item) -> follow(accounts, youtube, item) } }
        }
        scope.launch {
            while (true) {
                parseAccounts(settings.string(ACCOUNTS, "").value).values.forEach { flush(it) }
                delay(RETRY_EVERY_MS)
            }
        }
    }

    fun pending(service: ScrobbleService): Flow<Int> = settings.string(PENDING + service.id, "").map { parsePending(it).size }

    suspend fun setYoutube(on: Boolean) = settings.putBoolean(YOUTUBE, on)

    /** Signs in; throws [ScrobbleAuthException] for details the service turns down, IOException offline. */
    suspend fun connect(service: ScrobbleService, user: String, password: String, apiKey: String? = null, apiSecret: String? = null) {
        val account = when (service) {
            ScrobbleService.ListenBrainz -> ScrobbleAccount(service, ListenBrainzApi(password).validate(), password)
            ScrobbleService.LastFm, ScrobbleService.LibreFm -> {
                val key = if (service == ScrobbleService.LastFm) apiKey.orEmpty() else AudioscrobblerApi.LIBREFM_KEY
                val secret = if (service == ScrobbleService.LastFm) apiSecret.orEmpty() else AudioscrobblerApi.LIBREFM_KEY
                val (name, session) = audioscrobbler(service, key, secret).signIn(user, password)
                ScrobbleAccount(service, name, session, key.takeIf { service == ScrobbleService.LastFm }, secret.takeIf { service == ScrobbleService.LastFm })
            }
        }
        storeLock.withLock {
            val all = parseAccounts(settings.string(ACCOUNTS, "").value) + (service to account)
            settings.putString(ACCOUNTS, encodeAccounts(all))
        }
        expiredState.update { it - service }
        scope.launch { flush(account) }
    }

    /** Keeps an account another device already signed in with. */
    suspend fun adopt(account: ScrobbleAccount) {
        storeLock.withLock {
            val all = parseAccounts(settings.string(ACCOUNTS, "").value) + (account.service to account)
            settings.putString(ACCOUNTS, encodeAccounts(all))
        }
        expiredState.update { it - account.service }
        scope.launch { flush(account) }
    }

    suspend fun disconnect(service: ScrobbleService) {
        storeLock.withLock {
            settings.putString(ACCOUNTS, encodeAccounts(parseAccounts(settings.string(ACCOUNTS, "").value) - service))
            settings.putString(PENDING + service.id, "")
        }
        expiredState.update { it - service }
    }

    private suspend fun follow(accounts: Map<ScrobbleService, ScrobbleAccount>, youtube: Boolean, item: PlayableItem) {
        if (item is PlayableItem.YtMedia && !youtube) return
        if (item is PlayableItem.LocalMedia && isEpisode(item.uri)) return
        val (artist, track) = scrobbleMetadata(item) ?: return
        val startedAt = Clock.System.now().epochSeconds
        val album = (item as? PlayableItem.LocalMedia)?.album
        val playing = Scrobble(artist, track, album, item.knownDurationMs(), startedAt)
        accounts.values.forEach { account -> scope.launch { nowPlaying(account, playing) } }
        var listened = 0L
        var last = player.progress.value.positionMs
        while (true) {
            delay(SAMPLE_MS)
            val progress = player.progress.value
            val step = progress.positionMs - last
            last = progress.positionMs
            if (step in 1..MAX_STEP_MS) listened += step
            val duration = progress.durationMs
            if (duration < MIN_DURATION_MS) continue
            if (listened >= minOf(duration / 2, MAX_THRESHOLD_MS)) break
        }
        val listen = playing.copy(durationMs = player.progress.value.durationMs.takeIf { it > 0 } ?: playing.durationMs)
        storeLock.withLock {
            accounts.keys.forEach { service ->
                val queue = (parsePending(settings.string(PENDING + service.id, "").value) + listen).takeLast(MAX_PENDING)
                settings.putString(PENDING + service.id, encodePending(queue))
            }
        }
        accounts.values.forEach { account -> scope.launch { flush(account) } }
    }

    private suspend fun nowPlaying(account: ScrobbleAccount, s: Scrobble) {
        try {
            when (account.service) {
                ScrobbleService.ListenBrainz -> ListenBrainzApi(account.secret).nowPlaying(s)
                else -> audioscrobbler(account).nowPlaying(account.secret, s)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ScrobbleAuthException) {
            expiredState.update { it + account.service }
            log?.fork("now-playing", mapOf("service" to account.service.id))?.log(Logger.Level.WARN, "the service turned the sign-in down", e)
        } catch (e: Exception) {
            log?.fork("now-playing", mapOf("service" to account.service.id))?.log(Logger.Level.INFO, "now playing was not sent", e)
        }
    }

    /** Sends [account]'s queued listens, oldest first, until the queue is empty or the service can't take more now. */
    private suspend fun flush(account: ScrobbleAccount) {
        val lock = flushLocks.getValue(account.service)
        if (lock.isLocked) return
        lock.withLock {
            val batchSize = if (account.service == ScrobbleService.ListenBrainz) ListenBrainzApi.BATCH else AudioscrobblerApi.BATCH
            val flog = log?.fork("flush", mapOf("service" to account.service.id))
            while (true) {
                val batch = parsePending(settings.string(PENDING + account.service.id, "").value).take(batchSize)
                if (batch.isEmpty()) return
                try {
                    when (account.service) {
                        ScrobbleService.ListenBrainz -> ListenBrainzApi(account.secret).scrobble(batch)
                        else -> audioscrobbler(account).scrobble(account.secret, batch)
                    }
                    expiredState.update { it - account.service }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ScrobbleAuthException) {
                    expiredState.update { it + account.service }
                    flog?.log(Logger.Level.WARN, "the service turned the sign-in down; listens wait for a new one", e)
                    return
                } catch (e: ScrobbleRejectedException) {
                    flog?.log(Logger.Level.WARN, "the service refused ${batch.size} listens; they are dropped", e)
                } catch (e: Exception) {
                    flog?.log(Logger.Level.INFO, "listens could not be sent; trying again later", e)
                    return
                }
                storeLock.withLock {
                    val queue = parsePending(settings.string(PENDING + account.service.id, "").value)
                    settings.putString(PENDING + account.service.id, encodePending(queue.drop(batch.size)))
                }
            }
        }
    }

    /** Artists like [artist], from the connected Last.fm account, else ListenBrainz; empty with neither. */
    suspend fun similarArtists(artist: String, limit: Int): List<String> {
        val accounts = parseAccounts(settings.string(ACCOUNTS, "").value)
        accounts[ScrobbleService.LastFm]?.takeIf { it.apiKey != null }?.let { return audioscrobbler(it).similarArtists(artist, limit) }
        val listenBrainz = accounts[ScrobbleService.ListenBrainz] ?: return emptyList()
        val mbid = io.ymusic.ui.tags.MetadataLookup.artistMbid(artist) ?: return emptyList()
        return ListenBrainzApi(listenBrainz.secret).similarArtists(mbid, limit).filter { it.mbid != mbid }.map { it.name }
    }

    private fun audioscrobbler(account: ScrobbleAccount) =
        audioscrobbler(account.service, account.apiKey ?: AudioscrobblerApi.LIBREFM_KEY, account.apiSecret ?: AudioscrobblerApi.LIBREFM_KEY)

    private fun audioscrobbler(service: ScrobbleService, key: String, secret: String) =
        AudioscrobblerApi(if (service == ScrobbleService.LastFm) AudioscrobblerApi.LASTFM else AudioscrobblerApi.LIBREFM, key, secret)

    internal companion object {
        private const val ACCOUNTS = "scrobble.accounts"

        /** The accounts kept now, for handing to another device. */
        fun storedAccounts(settings: SettingsStore): Map<ScrobbleService, ScrobbleAccount> = parseAccounts(settings.string(ACCOUNTS, "").value)

        const val PENDING = "scrobble.pending."
        const val YOUTUBE = "scrobble.youtube"
        const val MAX_PENDING = 2_000
        const val RETRY_EVERY_MS = 15 * 60_000L
        const val SAMPLE_MS = 1_000L
        const val MAX_STEP_MS = 3_000L
        const val MIN_DURATION_MS = 30_000L
        const val MAX_THRESHOLD_MS = 240_000L

        fun PlayableItem.knownDurationMs(): Long? = when (this) {
            is PlayableItem.YtMedia -> durationMs
            is PlayableItem.LocalMedia -> durationMs
        }

        fun parseAccounts(stored: String): Map<ScrobbleService, ScrobbleAccount> {
            if (stored.isEmpty()) return emptyMap()
            val root = serverJson.parseToJsonElement(stored) as? JsonObject ?: return emptyMap()
            return ScrobbleService.entries.mapNotNull { service ->
                val o = root[service.id] as? JsonObject ?: return@mapNotNull null
                val secret = o.stringOrNull("secret") ?: return@mapNotNull null
                service to ScrobbleAccount(service, o.stringOrNull("user").orEmpty(), secret, o.stringOrNull("apiKey"), o.stringOrNull("apiSecret"))
            }.toMap()
        }

        fun encodeAccounts(all: Map<ScrobbleService, ScrobbleAccount>): String = buildJsonObject {
            all.values.forEach { a ->
                put(
                    a.service.id,
                    buildJsonObject {
                        put("user", a.user)
                        put("secret", a.secret)
                        a.apiKey?.let { put("apiKey", it) }
                        a.apiSecret?.let { put("apiSecret", it) }
                    },
                )
            }
        }.toString()

        fun parsePending(stored: String): List<Scrobble> = if (stored.isEmpty()) {
            emptyList()
        } else {
            (serverJson.parseToJsonElement(stored) as? JsonArray).orEmpty().mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                Scrobble(
                    artist = o.stringOrNull("a") ?: return@mapNotNull null,
                    track = o.stringOrNull("t") ?: return@mapNotNull null,
                    album = o.stringOrNull("l"),
                    durationMs = o.longOrNull("d"),
                    startedAtSec = o.longOrNull("s") ?: return@mapNotNull null,
                )
            }
        }

        fun encodePending(list: List<Scrobble>): String = buildJsonArray {
            list.forEach { s ->
                addJsonObject {
                    put("a", s.artist)
                    put("t", s.track)
                    s.album?.let { put("l", it) }
                    s.durationMs?.let { put("d", it) }
                    put("s", s.startedAtSec)
                }
            }
        }.toString()
    }
}

/**
 * Artist and title for a listen. A YouTube video gives them from an "Artist - Topic" channel, or from an
 * "Artist - Title" name with its "(Official Video)" kind of tags taken off; otherwise the channel is the artist.
 */
internal fun scrobbleMetadata(item: PlayableItem): Pair<String, String>? = when (item) {
    is PlayableItem.YtMedia -> {
        val title = item.title?.trim().orEmpty()
        val channel = item.artist?.trim().orEmpty()
        when {
            item.live || title.isEmpty() -> null
            channel.endsWith(" - Topic") -> channel.removeSuffix(" - Topic").trim() to cleanTitle(title)
            else -> {
                val dash = DASHES.mapNotNull { d -> title.indexOf(d).takeIf { it > 0 }?.let { it to d.length } }.minByOrNull { it.first }
                if (dash != null) {
                    title.substring(0, dash.first).trim() to cleanTitle(title.substring(dash.first + dash.second))
                } else {
                    channel.removeSuffix("VEVO").removeSuffix(" Official").removeSuffix(" - Official").trim() to cleanTitle(title)
                }
            }
        }?.takeIf { it.first.isNotEmpty() && it.second.isNotEmpty() }
    }
    is PlayableItem.LocalMedia -> {
        val artist = item.artist?.trim().orEmpty()
        val title = item.title?.trim().orEmpty()
        (artist to title).takeIf { artist.isNotEmpty() && title.isNotEmpty() }
    }
}

internal val DASHES = listOf(" - ", " – ", " — ")

private val VIDEO_TAG = Regex(
    """\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|visuali[sz]er|hd|4k|mv|m/v|testo|videoclip|clip)\b[^)\]]*[)\]]""",
    RegexOption.IGNORE_CASE,
)

internal fun cleanTitle(title: String): String = title.replace(VIDEO_TAG, "").substringBefore(" | ").trim().trim('"', '“', '”')
