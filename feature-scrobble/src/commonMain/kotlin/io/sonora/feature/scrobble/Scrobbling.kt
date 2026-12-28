package io.sonora.feature.scrobble

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.TrackKind
import io.sonora.core.model.TrackTitles
import io.sonora.core.spi.ListenBrainzReader
import io.sonora.core.spi.PlaybackEvent
import io.sonora.core.spi.PlaybackEventStream
import io.sonora.core.spi.ScrobbleAccount
import io.sonora.core.spi.ScrobbleFeature
import io.sonora.core.spi.ScrobbleService
import io.sonora.core.spi.listenedMs
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.longOrNull
import projectcommon.json.stringOrNull
import kotlin.time.Clock

/**
 * Sends what plays to the user's Last.fm, Libre.fm and ListenBrainz accounts: "now playing" when a song starts,
 * and a listen once it has played for half its length or four minutes, songs over 30 s only. Listens wait in a
 * queue kept in the settings until their service takes them, so none are lost offline. Podcast episodes and live
 * streams are left out, and YouTube videos where the user turned them off. It follows the playback only through
 * its [PlaybackEvent]s; [artistMbid] finds an artist's MusicBrainz id for ListenBrainz's similar artists.
 */
class Scrobbling(
    private val settings: SettingsStore,
    events: PlaybackEventStream,
    private val scope: CoroutineScope,
    log: Logger?,
    private val artistMbid: suspend (String) -> String?,
) : ScrobbleFeature {
    private val log = log?.fork("scrobbling")

    override val accounts: Flow<Map<ScrobbleService, ScrobbleAccount>> = settings.string(ACCOUNTS, "").map { parseAccounts(it, settings::unseal) }
    val youtube: StateFlow<Boolean> = settings.boolean(YOUTUBE, true)

    /** Services whose sign-in the service turned down since it was made. */
    private val expiredState = MutableStateFlow<Set<ScrobbleService>>(emptySet())
    val expired: StateFlow<Set<ScrobbleService>> = expiredState

    private val storeLock = Mutex()
    private val flushLocks = ScrobbleService.entries.associateWith { Mutex() }

    /** The song being listened to; only the events' collector touches it. */
    private var listening: Listening? = null

    private class Listening(val track: CanonicalTrack, val accounts: Collection<ScrobbleAccount>, val scrobble: Scrobble, var headMs: Long, var headAt: Long) {
        var listenedMs = 0L
    }

    init {
        scope.launch {
            events.events.collect { event ->
                when (event) {
                    is PlaybackEvent.TrackStarted -> start(event)
                    is PlaybackEvent.TrackProgress -> progress(event)
                    is PlaybackEvent.TrackCompleted -> listening = null
                    is PlaybackEvent.TrackLiked, is PlaybackEvent.QueueChanged -> Unit
                }
            }
        }
        scope.launch {
            sealStoredSecrets()
            while (true) {
                readAccounts().values.forEach { flush(it) }
                delay(RETRY_EVERY_MS)
            }
        }
    }

    override fun storedAccounts(): Map<ScrobbleService, ScrobbleAccount> = readAccounts()

    private fun readAccounts(): Map<ScrobbleService, ScrobbleAccount> = parseAccounts(settings.string(ACCOUNTS, "").value, settings::unseal)

    private suspend fun sealStoredSecrets() = storeLock.withLock {
        val stored = settings.string(ACCOUNTS, "").value
        if (stored.isEmpty()) return@withLock
        val root = json.parseToJsonElement(stored) as? JsonObject ?: return@withLock
        val plain = root.values.any { o ->
            listOf("secret", "apiSecret").any { settings.needsSealing((o as? JsonObject)?.stringOrNull(it).orEmpty()) }
        }
        if (plain) storeAccounts(readAccounts())
    }

    /**
     * Stores [all], keeping the accounts whose sealed secret does not open right now (but [disconnected]), so a
     * failed read erases nothing. Called under [storeLock].
     */
    private suspend fun storeAccounts(all: Map<ScrobbleService, ScrobbleAccount>, disconnected: ScrobbleService? = null) {
        val written = json.parseToJsonElement(encodeAccounts(settings::seal, all)) as JsonObject
        val stored = settings.string(ACCOUNTS, "").value
        val unopened = (if (stored.isEmpty()) null else json.parseToJsonElement(stored) as? JsonObject).orEmpty().filter { (id, account) ->
            val secret = (account as? JsonObject)?.stringOrNull("secret")
            id !in written && id != disconnected?.id && !secret.isNullOrEmpty() && settings.unseal(secret) == null
        }
        settings.putString(ACCOUNTS, JsonObject(written + unopened).toString())
    }

    override fun listenBrainz(token: String): ListenBrainzReader = ListenBrainzApi(token)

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
            storeAccounts(readAccounts() + (service to account))
        }
        expiredState.update { it - service }
        scope.launch { flush(account) }
    }

    override suspend fun adopt(account: ScrobbleAccount) {
        storeLock.withLock {
            storeAccounts(readAccounts() + (account.service to account))
        }
        expiredState.update { it - account.service }
        scope.launch { flush(account) }
    }

    suspend fun disconnect(service: ScrobbleService) {
        storeLock.withLock {
            storeAccounts(readAccounts() - service, disconnected = service)
            settings.putString(PENDING + service.id, "")
        }
        expiredState.update { it - service }
    }

    private fun start(event: PlaybackEvent.TrackStarted) {
        listening = null
        val accounts = storedAccounts()
        val track = event.track
        if (!settings.flow(AppSettings.scrobbleEnabled).value || accounts.isEmpty() || track.kind != TrackKind.Music) return
        val streamedVideo = track.uri.sourceType == YOUTUBE_SOURCE && !track.localCopy
        if (streamedVideo && !youtube.value) return
        val (artist, title) = listenMetadata(track, streamedVideo) ?: return
        val playing = Scrobble(artist, title, track.album?.title, track.durationMs, Clock.System.now().epochSeconds)
        accounts.values.forEach { account -> scope.launch { nowPlaying(account, playing) } }
        listening = Listening(track, accounts.values, playing, event.positionMs, event.atEpochMs)
    }

    private suspend fun progress(event: PlaybackEvent.TrackProgress) {
        val current = listening?.takeIf { it.track.uri == event.track } ?: return
        current.listenedMs += listenedMs(event.positionMs - current.headMs, event.atEpochMs - current.headAt)
        current.headMs = event.positionMs
        current.headAt = event.atEpochMs
        val duration = event.durationMs ?: return
        if (duration < MIN_DURATION_MS || current.listenedMs < minOf(duration / 2, MAX_THRESHOLD_MS)) return
        listening = null
        val listen = current.scrobble.copy(durationMs = duration)
        storeLock.withLock {
            current.accounts.forEach { account ->
                val queue = (parsePending(settings.string(PENDING + account.service.id, "").value) + listen).takeLast(MAX_PENDING)
                settings.putString(PENDING + account.service.id, encodePending(queue))
            }
        }
        current.accounts.forEach { account -> scope.launch { flush(account) } }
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

    override suspend fun similarArtists(artist: String, limit: Int): List<String> {
        val accounts = readAccounts()
        accounts[ScrobbleService.LastFm]?.takeIf { it.apiKey != null }?.let { return audioscrobbler(it).similarArtists(artist, limit) }
        val listenBrainz = accounts[ScrobbleService.ListenBrainz] ?: return emptyList()
        val mbid = artistMbid(artist) ?: return emptyList()
        return ListenBrainzApi(listenBrainz.secret).similarArtists(mbid, limit).filter { it.mbid != mbid }.map { it.name }
    }

    private fun audioscrobbler(account: ScrobbleAccount) =
        audioscrobbler(account.service, account.apiKey ?: AudioscrobblerApi.LIBREFM_KEY, account.apiSecret ?: AudioscrobblerApi.LIBREFM_KEY)

    private fun audioscrobbler(service: ScrobbleService, key: String, secret: String) =
        AudioscrobblerApi(if (service == ScrobbleService.LastFm) AudioscrobblerApi.LASTFM else AudioscrobblerApi.LIBREFM, key, secret)

    internal companion object {
        private const val ACCOUNTS = "scrobble.accounts"
        private val json = Json { ignoreUnknownKeys = true }

        const val PENDING = "scrobble.pending."
        const val YOUTUBE = "scrobble.youtube"
        const val MAX_PENDING = 2_000
        const val RETRY_EVERY_MS = 15 * 60_000L
        const val MIN_DURATION_MS = 30_000L
        const val MAX_THRESHOLD_MS = 240_000L

        fun parseAccounts(stored: String, unseal: (String) -> String? = { it }): Map<ScrobbleService, ScrobbleAccount> {
            if (stored.isEmpty()) return emptyMap()
            val root = json.parseToJsonElement(stored) as? JsonObject ?: return emptyMap()
            return ScrobbleService.entries.mapNotNull { service ->
                val o = root[service.id] as? JsonObject ?: return@mapNotNull null
                val secret = o.stringOrNull("secret")?.let(unseal) ?: return@mapNotNull null
                service to ScrobbleAccount(service, o.stringOrNull("user").orEmpty(), secret, o.stringOrNull("apiKey"), o.stringOrNull("apiSecret")?.let(unseal))
            }.toMap()
        }

        fun encodeAccounts(seal: (String) -> String, all: Map<ScrobbleService, ScrobbleAccount>): String = buildJsonObject {
            all.values.forEach { a ->
                put(
                    a.service.id,
                    buildJsonObject {
                        put("user", a.user)
                        put("secret", seal(a.secret))
                        a.apiKey?.let { put("apiKey", it) }
                        a.apiSecret?.let { put("apiSecret", seal(it)) }
                    },
                )
            }
        }.toString()

        fun parsePending(stored: String): List<Scrobble> = if (stored.isEmpty()) {
            emptyList()
        } else {
            (json.parseToJsonElement(stored) as? JsonArray).orEmpty().mapNotNull { e ->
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

/** A streamed video's artist and title come from its name and channel, anything else's from its tags. */
private fun listenMetadata(track: CanonicalTrack, streamedVideo: Boolean): Pair<String, String>? {
    val artist = track.artists.firstOrNull()?.name.orEmpty()
    if (streamedVideo) return TrackTitles.ofVideo(track.title, artist)
    val title = track.title.trim()
    return (artist.trim() to title).takeIf { it.first.isNotEmpty() && title.isNotEmpty() }
}

private const val YOUTUBE_SOURCE = "youtube"
