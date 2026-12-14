package io.ymusic.ui.server

import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServers
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Where the shell installed no server sources: no servers, and none can be added. */
internal object NoMusicServers : MusicServers {
    override fun accounts(): List<ServerAccount> = emptyList()

    override fun accountsFlow(): Flow<List<ServerAccount>> = flowOf(emptyList())

    override fun accountById(id: String): ServerAccount? = null

    override fun account(): ServerAccount? = null

    override fun accountFlow(): Flow<ServerAccount?> = flowOf(null)

    override fun storedAccounts(): List<ServerAccount> = emptyList()

    override fun storedAccountsFlow(): Flow<List<ServerAccount>> = flowOf(emptyList())

    override fun storedAccountById(id: String): ServerAccount? = null

    override suspend fun save(account: ServerAccount) = unsupported()

    override suspend fun update(account: ServerAccount) = unsupported()

    override suspend fun setActive(id: String) = Unit

    override suspend fun remove(id: String) = Unit

    override suspend fun migrate() = Unit

    override fun create(account: ServerAccount): MusicServer = unsupported()

    override suspend fun signIn(account: ServerAccount) = unsupported()

    override fun provide(kind: ServerKind, factory: (ServerAccount) -> MusicServer) = Unit

    private fun unsupported(): Nothing = error("music server: no server sources installed")
}
