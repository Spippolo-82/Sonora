package io.sonora.source.server

import io.ymusic.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import projectcommon.json.stringOrNull
import projectcommon.net.ServerTrust
import projectcommon.net.TrustedCertificate

private const val CERTIFICATES = "server.certificates"

/**
 * Hands the saved certificate choices to [ServerTrust] and saves every later one for as long as [scope] lives.
 * A choice made for a server that was never added, or was removed since, is left behind.
 */
internal fun installServerTrust(settings: SettingsStore, store: ServerAccountStore, scope: CoroutineScope) {
    val used = store.storedAccounts().flatMap { listOf(it.baseUrl, it.localUrl) }.mapNotNull(ServerTrust::endpointOf).toSet()
    ServerTrust.install(parseCertificates(settings.string(CERTIFICATES, "").value).filter { it.endpoint in used })
    scope.launch {
        ServerTrust.trusted.drop(1).collect { settings.putString(CERTIFICATES, formatCertificates(it.values)) }
    }
}

internal fun formatCertificates(certificates: Collection<TrustedCertificate>): String = JsonArray(
    certificates.map { c ->
        buildJsonObject {
            put("endpoint", c.endpoint)
            put("sha256", c.sha256)
            put("only", c.only)
            put("selfSigned", c.selfSigned)
            put("valid", c.valid)
            put("issuer", c.issuer)
            put("notAfter", c.notAfterMs)
            put("trustedAt", c.trustedAtMs)
        }
    },
).toString()

internal fun parseCertificates(stored: String): List<TrustedCertificate> {
    if (stored.isEmpty()) return emptyList()
    return (serverJson.parseToJsonElement(stored) as? JsonArray).orEmpty().mapNotNull { element ->
        val o = element as? JsonObject ?: return@mapNotNull null
        TrustedCertificate(
            endpoint = o.stringOrNull("endpoint") ?: return@mapNotNull null,
            sha256 = o.stringOrNull("sha256") ?: return@mapNotNull null,
            only = (o["only"] as? JsonPrimitive)?.booleanOrNull != false,
            selfSigned = (o["selfSigned"] as? JsonPrimitive)?.booleanOrNull == true,
            valid = (o["valid"] as? JsonPrimitive)?.booleanOrNull == true,
            issuer = o.stringOrNull("issuer").orEmpty(),
            notAfterMs = (o["notAfter"] as? JsonPrimitive)?.longOrNull ?: 0L,
            trustedAtMs = (o["trustedAt"] as? JsonPrimitive)?.longOrNull ?: 0L,
        )
    }
}
