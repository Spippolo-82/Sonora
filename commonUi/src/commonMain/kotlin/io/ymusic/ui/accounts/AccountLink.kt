package io.ymusic.ui.accounts

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectFeature
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Accounts handed between linked devices over Sonora Connect ([transport]): sent to a device whose screen waits for
 * them, or taken from one that offers them. [importer] saves the accounts besides YouTube.
 */
class AccountLink(val transport: ConnectFeature, private val importer: suspend (SharedAccounts) -> Unit) {
    /** Set while a screen of this device waits for a linked device's accounts. */
    var accountInbox: AccountInbox? = null

    /** Set while a screen of this device shows its code to hand accounts to the device that scans it. */
    var accountOutbox: AccountOutbox? = null

    init {
        transport.handle(ACCOUNTS) { _, message ->
            val inbox = accountInbox ?: throw ConnectException(ConnectException.Reason.Refused, "accounts: no screen waits for them")
            receive(inbox, SharedAccounts.parse(message["accounts"] as? JsonObject ?: JsonObject(emptyMap())))
            JsonObject(emptyMap())
        }
        transport.handle(PULL) { peerId, _ ->
            val outbox = accountOutbox ?: throw ConnectException(ConnectException.Reason.Refused, "accounts.pull: no screen offers them")
            outbox.sent(transport.peers.value.firstOrNull { it.id == peerId }?.name ?: peerId)
            buildJsonObject { put("accounts", outbox.accounts.toJson()) }
        }
    }

    /** Hands [peerId] the accounts the user picked; refused unless a screen there waits for them. */
    suspend fun sendAccounts(peerId: String, accounts: SharedAccounts) {
        transport.request(peerId, buildJsonObject { put("t", ACCOUNTS); put("accounts", accounts.toJson()) })
    }

    /** Takes the accounts [peerId] offers on its screen and saves them here, as a sent set is; returns them. */
    suspend fun pullAccounts(peerId: String, inbox: AccountInbox): SharedAccounts {
        val answer = transport.request(peerId, buildJsonObject { put("t", PULL) })
        val accounts = SharedAccounts.parse(answer["accounts"] as? JsonObject ?: JsonObject(emptyMap()))
        receive(inbox, accounts)
        return accounts
    }

    suspend fun errorText(error: ConnectException): String = transport.errorMessage(error)

    private suspend fun receive(inbox: AccountInbox, accounts: SharedAccounts) {
        importer(accounts.copy(youtube = emptyList()))
        if (accounts.youtube.isNotEmpty() && !inbox.youtube(accounts.youtube)) {
            throw ConnectException(ConnectException.Reason.Refused, "accounts: the YouTube cookies were turned down")
        }
        inbox.received(accounts)
    }

    private companion object {
        const val ACCOUNTS = "accounts"
        const val PULL = "accounts.pull"
    }
}
