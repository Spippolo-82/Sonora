package io.ymusic.ui.accounts

import io.sonora.core.spi.Podcast
import io.sonora.core.spi.ScrobbleAccount
import io.sonora.core.spi.ScrobbleService
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerKind
import io.ymusic.ui.SessionCookie
import io.ymusic.ui.decodeCookies
import io.ymusic.ui.encodeCookies
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import projectcommon.json.objects
import projectcommon.json.stringOrNull

/** The accounts one device hands another over a Connect link; the user picks which. */
data class SharedAccounts(
    val youtube: List<SessionCookie> = emptyList(),
    val servers: List<ServerAccount> = emptyList(),
    val scrobbles: List<ScrobbleAccount> = emptyList(),
    val podcasts: List<Podcast> = emptyList(),
    /** App preferences picked by [SettingsTransfer]; empty when not sent. */
    val settings: Map<String, String> = emptyMap(),
    val marks: List<SavedMark> = emptyList(),
) {
    fun isEmpty() = youtube.isEmpty() && servers.isEmpty() && scrobbles.isEmpty() && podcasts.isEmpty() && settings.isEmpty() && marks.isEmpty()

    fun toJson(): JsonObject = buildJsonObject {
        if (youtube.isNotEmpty()) put("youtube", encodeCookies(youtube).decodeToString())
        putJsonArray("servers") {
            servers.forEach { s ->
                addJsonObject {
                    put("kind", s.kind.key)
                    if (s.id.isNotEmpty()) put("id", s.id)
                    put("url", s.baseUrl)
                    put("user", s.username)
                    put("password", s.password)
                    if (s.name.isNotEmpty()) put("name", s.name)
                    if (s.localUrl.isNotEmpty()) put("localUrl", s.localUrl)
                    if (s.shareUrl.isNotEmpty()) put("shareUrl", s.shareUrl)
                    if (s.homeWifi.isNotEmpty()) putJsonArray("homeWifi") { s.homeWifi.forEach { add(JsonPrimitive(it)) } }
                    if (s.autoLocal) put("autoLocal", true)
                    if (s.cleartextSince > 0) put("cleartext", s.cleartextSince)
                    if (s.kind == ServerKind.Subsonic) put("plainPassword", s.plainPassword)
                }
            }
        }
        putJsonArray("scrobbles") {
            scrobbles.forEach { a ->
                addJsonObject {
                    put("service", a.service.id)
                    put("user", a.user)
                    put("secret", a.secret)
                    a.apiKey?.let { put("apiKey", it) }
                    a.apiSecret?.let { put("apiSecret", it) }
                }
            }
        }
        if (settings.isNotEmpty()) put("settings", JsonObject(settings.mapValues { JsonPrimitive(it.value) }))
        if (marks.isNotEmpty()) put("marks", marks.toJson())
        putJsonArray("podcasts") {
            podcasts.forEach { p ->
                addJsonObject {
                    put("feed", p.feedUrl)
                    put("title", p.title)
                    put("author", p.author)
                    p.imageUrl?.let { put("image", it) }
                }
            }
        }
    }

    companion object {
        fun parse(o: JsonObject) = SharedAccounts(
            youtube = o.stringOrNull("youtube")?.let { decodeCookies(it.encodeToByteArray()) }.orEmpty(),
            servers = o.objects("servers").mapNotNull { s ->
                val kind = ServerKind.of(s.stringOrNull("kind").orEmpty()) ?: return@mapNotNull null
                ServerAccount(
                    kind,
                    s.stringOrNull("url") ?: return@mapNotNull null,
                    s.stringOrNull("user").orEmpty(),
                    s.stringOrNull("password").orEmpty(),
                    id = s.stringOrNull("id").orEmpty(),
                    name = s.stringOrNull("name").orEmpty(),
                    localUrl = s.stringOrNull("localUrl").orEmpty(),
                    homeWifi = (s["homeWifi"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
                    autoLocal = (s["autoLocal"] as? JsonPrimitive)?.booleanOrNull == true,
                    shareUrl = s.stringOrNull("shareUrl").orEmpty(),
                    cleartextSince = (s["cleartext"] as? JsonPrimitive)?.longOrNull ?: 0L,
                    plainPassword = (s["plainPassword"] as? JsonPrimitive)?.booleanOrNull ?: (kind == ServerKind.Subsonic),
                )
            },
            scrobbles = o.objects("scrobbles").mapNotNull { a ->
                ScrobbleAccount(
                    ScrobbleService.entries.firstOrNull { it.id == a.stringOrNull("service") } ?: return@mapNotNull null,
                    a.stringOrNull("user").orEmpty(),
                    a.stringOrNull("secret") ?: return@mapNotNull null,
                    a.stringOrNull("apiKey"),
                    a.stringOrNull("apiSecret"),
                )
            },
            settings = (o["settings"] as? JsonObject).orEmpty().mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }.toMap(),
            marks = o.objects("marks").mapNotNull(::savedMarkOf),
            podcasts = o.objects("podcasts").mapNotNull { p ->
                Podcast(p.stringOrNull("feed") ?: return@mapNotNull null, p.stringOrNull("title").orEmpty(), p.stringOrNull("author").orEmpty(), p.stringOrNull("image"))
            },
        )
    }
}

/**
 * Open while a screen of this device waits for a linked device's accounts. [youtube] signs in with the cookies and
 * says whether that worked; [received] hears what came, once it is saved.
 */
class AccountInbox(val youtube: suspend (List<SessionCookie>) -> Boolean, val received: (SharedAccounts) -> Unit = {})

/**
 * Open while a screen of this device shows its code to hand [accounts] to the device that scans it; [sent] hears
 * the name of the device that took them.
 */
class AccountOutbox(val accounts: SharedAccounts, val sent: (peerName: String) -> Unit = {})
