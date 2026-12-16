package io.sonora.source.server

import io.sonora.core.spi.server.ServerAccount
import kmphttp.RequestBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import projectcommon.net.NetworkMetering
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The network the device is on, as the shell can tell it. A shell that can't name Wi-Fi networks leaves it as is. */
object HomeNetwork {
    /** The Wi-Fi network's name, or null off Wi-Fi or when the name can't be read. */
    var wifiName: () -> String? = { null }

    /** Whether this platform can name Wi-Fi networks at all. */
    var namesWifi: Boolean = false

    /** Whether the Wi-Fi's name can be read now (Android hides it without the location permission). */
    var canReadWifi: () -> Boolean = { true }

    /** Asks for what reading the Wi-Fi name needs (location on Android); true when it can be read. */
    var requestAccess: suspend () -> Boolean = { false }

    /** The device's IPv4 addresses on the active network, each with its prefix length; reading them needs no permission. */
    var localAddresses: () -> List<Pair<String, Int>> = { emptyList() }

    /** Opens this app's page of the system settings, where the location permission is given back; null where there is none. */
    var openSettings: (() -> Unit)? = null

    /** Bumped on every network change. */
    val changes = MutableStateFlow(0)
}

/**
 * Picks each server's address: the home one on a home Wi-Fi network or inside a home subnet, or, where neither matches and the
 * device isn't on mobile data (a cable, a desktop), when the home address answers; the main one otherwise.
 */
internal object ServerEndpoints {
    private val atHome = MutableStateFlow<Set<String>>(emptySet())

    /** The ids of the servers reached at their home address now. */
    val home: StateFlow<Set<String>> = atHome

    fun effective(account: ServerAccount): ServerAccount =
        if (account.id in atHome.value && account.localUrl.isNotBlank()) {
            account.copy(baseUrl = normalizeBaseUrl(account.localUrl), mainUrl = account.baseUrl)
        } else {
            account
        }

    private var started = false

    fun start(store: ServerAccountStore, scope: CoroutineScope) {
        if (started) return
        started = true
        scope.launch {
            combine(store.storedAccountsFlow(), HomeNetwork.changes) { accounts, _ -> accounts }.collectLatest { accounts ->
                while (true) {
                    val home = accounts.filter { it.autoLocal && it.localUrl.isNotBlank() && atHome(it) }.map { it.id }.toSet()
                    if (home != atHome.value) atHome.value = home
                    // Nothing announces a cable being plugged in or a desktop moving: look again now and then.
                    if (accounts.none { it.autoLocal && it.localUrl.isNotBlank() }) break
                    delay(2.minutes)
                }
            }
        }
    }

    private suspend fun atHome(account: ServerAccount): Boolean {
        val subnets = account.homeWifi.mapNotNull(HomeSubnet::parse)
        val names = account.homeWifi.filter { HomeSubnet.parse(it) == null }
        if (subnets.isNotEmpty()) {
            val addresses = HomeNetwork.localAddresses().map { it.first }
            if (addresses.any { address -> subnets.any { address in it } }) return true
            if (names.isEmpty() && addresses.isNotEmpty()) return false
        }
        val wifi = HomeNetwork.wifiName()?.trim()
        if (wifi != null && names.isNotEmpty()) return names.any { it.trim() == wifi }
        if (NetworkMetering.metered()) return false
        return answers(normalizeBaseUrl(account.localUrl))
    }

    /** Whether anything answers HTTP at [url] within a moment. */
    suspend fun answers(url: String): Boolean = try {
        withTimeoutOrNull(2.seconds) {
            withContext(Dispatchers.IO) {
                serverHttp.execute(RequestBuilder().url(url).build()).use { true }
            }
        } == true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Not reaching the home address is the answer itself: away from home.
        false
    }
}
