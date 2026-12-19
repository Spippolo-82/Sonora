package io.sonora.source.server

import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.server.MusicServers
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerSource
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Installs [MusicServers] in [features] and the sign-in form in [uiExtensions], then keeps every added
 * server registered in [sources] for as long as [scope] lives: one source per account, re-registered when
 * its address, its sign-in or [AppSettings.activeSources] changes.
 */
fun installServerSources(
    sources: SourceRegistry,
    features: FeatureRegistry,
    uiExtensions: UiExtensionRegistry,
    settings: SettingsStore,
    scope: CoroutineScope,
): MusicServers {
    val directory = ServerDirectory(settings)
    installServerTrust(settings, directory.store, scope)
    features.install<MusicServers>(directory)
    uiExtensions.register(ServerAccountFormSlotImpl(directory))
    uiExtensions.register(ServerCertificateSlotImpl())
    ServerEndpoints.start(directory.store, scope)
    scope.launch {
        var registered = emptyMap<String, Pair<ServerAccount, Boolean>>()
        combine(directory.accountsFlow(), directory.providedKinds, settings.flow(AppSettings.activeSources)) { accounts, _, active ->
            accounts.filter { directory.serves(it.kind) }.map { it to isSwitchedOn(it, active) }
        }.distinctUntilChanged().collect { wanted ->
            val now = wanted.associateBy { (account, _) -> ServerSource.instanceId(account) }
            sources.activeSources.value
                .filter { it.sourceType == ServerSource.SOURCE_TYPE && it.id !in now }
                .forEach { sources.unregister(it.sourceType, it.id) }
            now.filter { (id, server) -> registered[id] != server }
                .forEach { (_, server) -> sources.register(ServerSourceExtension(directory.create(server.first), server.second)) }
            registered = now
        }
    }
    return directory
}

/** Blank [AppSettings.activeSources] means every source is on; a server's key there is `server:<id>`. */
internal fun isSwitchedOn(account: ServerAccount, stored: String): Boolean {
    val keys = stored.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    return keys.isEmpty() || "server:${account.id}" in keys
}
