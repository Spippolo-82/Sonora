package io.sonora.core.spi.server

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.AppFeatureComponent
import io.sonora.core.spi.SourceCapability
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Every added server is a source instance of type [SOURCE_TYPE]: its [MediaUri]s are
 * `sonora://server/<instance id>/<entityType>/<server's own id>`.
 */
object ServerSource {
    const val SOURCE_TYPE = "server"

    private const val SINGLE_INSTANCE = "default"

    fun instanceId(account: ServerAccount): String = account.id.ifEmpty { account.baseUrl }.ifEmpty { SINGLE_INSTANCE }

    fun uri(account: ServerAccount, type: MediaEntityType, id: String): MediaUri = MediaUri(SOURCE_TYPE, instanceId(account), type, id)
}

/** The [MusicServer] behind a registered server source, for screens not yet on the canonical capabilities. */
interface MusicServerCapability : SourceCapability {
    val server: MusicServer
}

/**
 * The music servers the user added, one of them active: the one the server pages, lyrics, Auto DJ and
 * downloads talk to. Accounts come at the address to use now (the home one on a home network) unless
 * named stored, which is the address the user saved.
 */
interface MusicServers : AppFeatureComponent {
    fun accounts(): List<ServerAccount>

    fun accountsFlow(): Flow<List<ServerAccount>>

    fun accountById(id: String): ServerAccount?

    /** The active server, or null when none was added. */
    fun account(): ServerAccount?

    fun accountFlow(): Flow<ServerAccount?>

    fun storedAccounts(): List<ServerAccount>

    fun storedAccountsFlow(): Flow<List<ServerAccount>>

    fun storedAccountById(id: String): ServerAccount?

    /** Adds [account] (replacing one with the same server and user) and makes it the active one. */
    suspend fun save(account: ServerAccount)

    /** Replaces the server with [account]'s id, keeping its place in the list and the active server. */
    suspend fun update(account: ServerAccount)

    suspend fun setActive(id: String)

    suspend fun remove(id: String)

    /** Moves a sign-in saved before servers became a list into the list. */
    suspend fun migrate()

    /** A client for [account]: for a saved account the one already made for it while it is unchanged, so readers share its sign-in. */
    fun create(account: ServerAccount): MusicServer

    /** Signs in at the main address, or, from inside a home network that can't reach it, at the home one. */
    suspend fun signIn(account: ServerAccount)

    /** Makes [kind]'s clients with [factory], for a kind the app itself serves (a WebDAV folder). */
    fun provide(kind: ServerKind, factory: (ServerAccount) -> MusicServer)

    /** The stored servers with a home Wi-Fi listed by name while this device cannot read the Wi-Fi's name (Android without the location permission). */
    fun unreadableHomeWifi(): Flow<List<ServerAccount>> = flowOf(emptyList())

    /** Asks for what reading the Wi-Fi's name needs, or opens the system settings where it is given back; true once it can be read. */
    suspend fun requestWifiAccess(): Boolean = false

    /** Adds the subnet the device is on now to [account]'s home networks; false when the device is on none. */
    suspend fun addCurrentSubnet(account: ServerAccount): Boolean = false
}
