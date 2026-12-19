package io.sonora.source.server

import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServers
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAuthException
import io.sonora.core.spi.server.ServerKind
import io.ymusic.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

/** The added servers over the settings, with a client per [ServerKind]: the APIs here, others as the app provides them. */
internal class ServerDirectory(private val settings: SettingsStore) : MusicServers {
    val store = ServerAccountStore(settings)

    private val provided = MutableStateFlow<Map<ServerKind, (ServerAccount) -> MusicServer>>(emptyMap())

    /** The kinds the app serves itself, so their sources come once it [provide]s them. */
    val providedKinds: StateFlow<Map<ServerKind, (ServerAccount) -> MusicServer>> = provided.asStateFlow()

    override fun accounts(): List<ServerAccount> = store.accounts()

    override fun accountsFlow(): Flow<List<ServerAccount>> = store.accountsFlow()

    override fun accountById(id: String): ServerAccount? = store.accountById(id)

    override fun account(): ServerAccount? = store.account()

    override fun accountFlow(): Flow<ServerAccount?> = store.accountFlow()

    override fun storedAccounts(): List<ServerAccount> = store.storedAccounts()

    override fun storedAccountsFlow(): Flow<List<ServerAccount>> = store.storedAccountsFlow()

    override fun storedAccountById(id: String): ServerAccount? = store.storedAccountById(id)

    override suspend fun save(account: ServerAccount) = store.save(account)

    override suspend fun update(account: ServerAccount) = store.update(account)

    override suspend fun setActive(id: String) = store.setActive(id)

    override suspend fun remove(id: String) {
        store.remove(id)
        clients.update { it - id }
    }

    override suspend fun migrate() = store.migrate()

    override fun provide(kind: ServerKind, factory: (ServerAccount) -> MusicServer) = provided.update { it + (kind to factory) }

    override fun unreadableHomeWifi(): Flow<List<ServerAccount>> = combine(store.storedAccountsFlow(), HomeNetwork.changes) { accounts, _ ->
        if (!HomeNetwork.namesWifi || HomeNetwork.canReadWifi()) emptyList() else accounts.filter { it.listsWifiByName() }
    }

    override suspend fun requestWifiAccess(): Boolean {
        val granted = HomeNetwork.requestAccess()
        if (granted) HomeNetwork.changes.value++ else HomeNetwork.openSettings?.invoke()
        return granted
    }

    override suspend fun addCurrentSubnet(account: ServerAccount): Boolean {
        val subnet = currentHomeSubnet()?.toString() ?: return false
        val stored = store.storedAccountById(account.id) ?: account
        if (subnet !in stored.homeWifi) store.update(stored.copy(homeWifi = stored.homeWifi + subnet))
        HomeNetwork.changes.value++
        return true
    }

    /** Whether [create] can make a client for [kind] now. */
    fun serves(kind: ServerKind): Boolean = kind != ServerKind.WebDav || kind in provided.value

    /** The client last made for each saved account: one sign-in serves every reader of that server. */
    private val clients = MutableStateFlow<Map<String, MusicServer>>(emptyMap())

    override fun create(account: ServerAccount): MusicServer {
        if (account.id.isEmpty()) return make(account)
        clients.value[account.id]?.takeIf { it.account == account }?.let { return it }
        return make(account).also { made -> clients.update { it + (account.id to made) } }
    }

    private fun make(account: ServerAccount): MusicServer = when (account.kind) {
        ServerKind.Navidrome -> NavidromeClient(account, streamKbps = { streamKbps(settings) })
        ServerKind.Subsonic -> SubsonicServer(account, streamKbps = { streamKbps(settings) })
        ServerKind.Jellyfin -> JellyfinServer(account, deviceId = { store.deviceId() }, streamKbps = { streamKbps(settings) })
        ServerKind.Plex -> PlexServer(account) { store.deviceId() }
        ServerKind.WebDav -> provided.value[account.kind]?.invoke(account)
            ?: error("music server: no client for ${account.kind.key}")
    }

    override suspend fun signIn(account: ServerAccount) {
        try {
            make(account).signIn()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ServerAuthException) {
            throw e
        } catch (e: Exception) {
            if (!account.autoLocal || account.localUrl.isBlank() || e.asksTheUser()) throw e
            make(account.copy(baseUrl = account.localUrl, mainUrl = account.baseUrl)).signIn()
        }
    }
}

private fun ServerAccount.listsWifiByName(): Boolean = autoLocal && homeWifi.any { HomeSubnet.parse(it) == null }
