package io.sonora.source.server

import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerKind
import io.ymusic.settings.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import projectcommon.json.stringOrNull
import kotlin.random.Random

private const val ACCOUNTS = "server.accounts"
private const val ACTIVE = "server.active"
private const val KIND = "server.kind"
private const val URL = "server.url"
private const val USER = "server.user"
private const val PASSWORD = "server.password"
private const val DEVICE_ID = "server.device_id"
private const val LAST_KIND = "server.last_kind"
private const val LAST_USER = "server.last_user"
private const val LEGACY_URL = "navidrome.url"
private const val LEGACY_USER = "navidrome.user"
private const val LEGACY_PASSWORD = "navidrome.password"
private const val SINGLE_ID = "first"

/**
 * The music servers the user added, one of them active: the one the server pages, lyrics, Auto DJ and
 * downloads talk to. Kept as a JSON list; a sign-in saved before there could be several still counts.
 */
internal class ServerAccountStore(private val settings: SettingsStore) {
    /** The servers, each at the address to use now: the home one where [ServerEndpoints] found the home network. */
    fun accounts(): List<ServerAccount> = storedAccounts().map(ServerEndpoints::effective)

    /** The servers as the user saved them, each at its main address. */
    fun storedAccounts(): List<ServerAccount> {
        val stored = settings.string(ACCOUNTS, "").value
        if (stored.isNotEmpty()) return parse(stored)
        return listOfNotNull(singleAccount())
    }

    fun storedAccountsFlow(): Flow<List<ServerAccount>> =
        combine(storedKeys.map { settings.string(it, "") }) { storedAccounts() }.distinctUntilChanged()

    fun storedAccountById(id: String): ServerAccount? = storedAccounts().firstOrNull { it.id == id }

    /** The active server, or null when none was added. */
    fun account(): ServerAccount? {
        val all = accounts()
        val active = settings.string(ACTIVE, "").value
        return all.firstOrNull { it.id == active } ?: all.firstOrNull()
    }

    fun accountsFlow(): Flow<List<ServerAccount>> =
        combine(storedKeys.map { settings.string(it, "") } + ServerEndpoints.home) { accounts() }.distinctUntilChanged()

    fun accountFlow(): Flow<ServerAccount?> =
        combine(storedKeys.map { settings.string(it, "") } + ServerEndpoints.home) { account() }.distinctUntilChanged()

    fun accountById(id: String): ServerAccount? = accounts().firstOrNull { it.id == id }

    /** What the sign-in form starts from: the last server's kind and user. */
    fun lastServer(): Triple<ServerKind, String, String> = Triple(
        ServerKind.of(settings.string(LAST_KIND, "").value) ?: ServerKind.Navidrome,
        "",
        settings.string(LAST_USER, "").value,
    )

    /** Adds [account] (replacing one with the same server and user) and makes it the active one. */
    suspend fun save(account: ServerAccount) {
        val existing = storedAccounts()
        val same = existing.firstOrNull { it.kind == account.kind && it.baseUrl == account.baseUrl && it.username == account.username }
        val saved = account.copy(id = same?.id ?: account.id.ifEmpty { newId() }, name = account.name.ifBlank { same?.name.orEmpty() })
        val list = existing.map { if (it.id == saved.id) saved else it }.let { if (same == null) it + saved else it }
        store(list)
        settings.putString(ACTIVE, saved.id)
        settings.putString(LAST_KIND, saved.kind.key)
        settings.putString(LAST_USER, saved.username)
    }

    /** Replaces the server with [account]'s id, keeping its place in the list, the active server and its source key. */
    suspend fun update(account: ServerAccount) {
        store(storedAccounts().map { if (it.id == account.id) account else it })
        settings.putString(LAST_KIND, account.kind.key)
        settings.putString(LAST_USER, account.username)
    }

    suspend fun setActive(id: String) {
        settings.putString(ACTIVE, id)
    }

    suspend fun remove(id: String) {
        val list = storedAccounts().filter { it.id != id }
        store(list)
        if (settings.string(ACTIVE, "").value == id) settings.putString(ACTIVE, list.firstOrNull()?.id.orEmpty())
    }

    /** Moves a sign-in saved under the single-server keys into the list, and seals passwords saved as plain text. */
    suspend fun migrate() {
        val stored = settings.string(ACCOUNTS, "").value
        if (stored.isNotEmpty()) {
            if (plainPasswords(stored)) store(parse(stored))
            return
        }
        val single = singleAccount() ?: return
        store(listOf(single))
        settings.putString(ACTIVE, single.id)
    }

    private suspend fun store(list: List<ServerAccount>) {
        val unopened = unopenedPasswords()
        settings.putString(
            ACCOUNTS,
            JsonArray(
                list.map { a ->
                    buildJsonObject {
                        put("id", a.id)
                        put("kind", a.kind.key)
                        put("url", a.baseUrl)
                        put("user", a.username)
                        put("password", if (a.password.isEmpty()) unopened[a.id].orEmpty() else settings.seal(a.password))
                        if (a.name.isNotEmpty()) put("name", a.name)
                        if (a.localUrl.isNotEmpty()) put("localUrl", a.localUrl)
                        if (a.homeWifi.isNotEmpty()) put("homeWifi", JsonArray(a.homeWifi.map(::JsonPrimitive)))
                        if (a.autoLocal) put("autoLocal", true)
                        if (a.shareUrl.isNotEmpty()) put("shareUrl", a.shareUrl)
                        if (a.cleartextSince > 0) put("cleartext", a.cleartextSince)
                        if (a.kind == ServerKind.Subsonic) put("plainPassword", a.plainPassword)
                    }
                },
            ).toString(),
        )
        for (key in listOf(KIND, URL, USER, PASSWORD, LEGACY_URL, LEGACY_USER, LEGACY_PASSWORD)) settings.remove(key)
    }

    private fun parse(stored: String): List<ServerAccount> =
        (serverJson.parseToJsonElement(stored) as? JsonArray).orEmpty().mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val kind = ServerKind.of(o.stringOrNull("kind").orEmpty()) ?: return@mapNotNull null
            ServerAccount(
                kind = kind,
                baseUrl = o.stringOrNull("url") ?: return@mapNotNull null,
                username = o.stringOrNull("user") ?: return@mapNotNull null,
                password = o.stringOrNull("password")?.let(settings::unseal).orEmpty(),
                id = o.stringOrNull("id") ?: return@mapNotNull null,
                name = o.stringOrNull("name").orEmpty(),
                localUrl = o.stringOrNull("localUrl").orEmpty(),
                homeWifi = (o["homeWifi"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
                autoLocal = (o["autoLocal"] as? JsonPrimitive)?.booleanOrNull == true,
                shareUrl = o.stringOrNull("shareUrl").orEmpty(),
                cleartextSince = (o["cleartext"] as? JsonPrimitive)?.longOrNull ?: 0L,
                // An account saved before the question existed keeps signing in as it did.
                plainPassword = (o["plainPassword"] as? JsonPrimitive)?.booleanOrNull ?: (kind == ServerKind.Subsonic),
            )
        }

    /** The sealed passwords that do not open right now, by account: a write keeps them, so a failed read erases nothing. */
    private fun unopenedPasswords(): Map<String, String> {
        val stored = settings.string(ACCOUNTS, "").value.ifEmpty { return emptyMap() }
        return (serverJson.parseToJsonElement(stored) as? JsonArray).orEmpty().mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val id = o.stringOrNull("id") ?: return@mapNotNull null
            val password = o.stringOrNull("password")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            if (settings.unseal(password) == null) id to password else null
        }.toMap()
    }

    private fun plainPasswords(stored: String): Boolean =
        (serverJson.parseToJsonElement(stored) as? JsonArray).orEmpty().any { element ->
            settings.needsSealing((element as? JsonObject)?.stringOrNull("password").orEmpty())
        }

    /** The one account saved before servers became a list (under the Navidrome-only keys before that). */
    private fun singleAccount(): ServerAccount? {
        val kind = ServerKind.of(settings.string(KIND, "").value)
        val (url, user, password) = if (kind == null) {
            Triple(settings.string(LEGACY_URL, "").value, settings.string(LEGACY_USER, "").value, settings.string(LEGACY_PASSWORD, "").value)
        } else {
            Triple(settings.string(URL, "").value, settings.string(USER, "").value, settings.string(PASSWORD, "").value)
        }
        if (url.isEmpty() || user.isEmpty()) return null
        return ServerAccount(kind ?: ServerKind.Navidrome, url, user, password, id = SINGLE_ID)
    }

    private val storedKeys = listOf(ACCOUNTS, ACTIVE, KIND, URL, USER, PASSWORD, LEGACY_URL, LEGACY_USER, LEGACY_PASSWORD)

    private fun newId(): String = (1..12).map { "0123456789abcdef"[Random.nextInt(16)] }.joinToString("")

    /** A stable id Jellyfin and Plex use to tell this install's sessions apart. */
    suspend fun deviceId(): String = settings.string(DEVICE_ID, "").value.ifEmpty {
        val id = (1..32).map { "0123456789abcdef"[Random.nextInt(16)] }.joinToString("")
        settings.putString(DEVICE_ID, id)
        id
    }
}
