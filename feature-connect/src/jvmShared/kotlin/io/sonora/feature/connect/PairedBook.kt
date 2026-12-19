package io.sonora.feature.connect

import io.sonora.core.spi.DeviceKind
import io.sonora.feature.connect.ConnectWire.KEY_BYTES
import io.sonora.feature.connect.ConnectWire.PEERS
import io.sonora.feature.connect.ConnectWire.b64
import io.sonora.feature.connect.ConnectWire.unb64
import io.ymusic.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import projectcommon.json.boolOrNull
import projectcommon.json.stringOrNull

/** The paired devices, kept in the settings. */
internal class PairedBook(private val settings: SettingsStore) {
    private val state = MutableStateFlow(load())
    val paired: StateFlow<Map<String, PairedDevice>> = state

    suspend fun add(device: PairedDevice) {
        state.update { it + (device.id to device) }
        save()
    }

    /** [peerId] proved a beacon with its key. */
    suspend fun signsBeacons(peerId: String) {
        val before = state.getAndUpdate { known -> known[peerId]?.let { known + (peerId to it.copy(signsBeacons = true)) } ?: known }
        if (before[peerId]?.signsBeacons == false) save()
    }

    /** [peerId] says what it is. */
    suspend fun kind(peerId: String, kind: DeviceKind) {
        val before = state.getAndUpdate { known -> known[peerId]?.let { known + (peerId to it.copy(kind = kind)) } ?: known }
        if (before[peerId]?.let { it.kind != kind } == true) save()
    }

    suspend fun forget(peerId: String) {
        state.update { it - peerId }
        save()
    }

    /** Seals pairing keys saved as plain text. */
    suspend fun sealStoredKeys() {
        val raw = settings.string(PEERS, "").value.ifEmpty { return }
        val list = Json.parseToJsonElement(raw) as? JsonArray ?: return
        if (list.any { settings.needsSealing((it as? JsonObject)?.stringOrNull("key").orEmpty()) }) save()
    }

    private fun load(): Map<String, PairedDevice> {
        val raw = settings.string(PEERS, "").value.ifEmpty { return emptyMap() }
        val list = Json.parseToJsonElement(raw) as? JsonArray ?: return emptyMap()
        return list.filterIsInstance<JsonObject>().mapNotNull { o ->
            val id = o.stringOrNull("id") ?: return@mapNotNull null
            val key = o.stringOrNull("key")?.let(settings::unseal)?.let(::unb64)?.takeIf { it.size == KEY_BYTES } ?: return@mapNotNull null
            PairedDevice(id, o.stringOrNull("name") ?: id, key, o.boolOrNull("signs") == true, deviceKind(o.stringOrNull("kind")))
        }.associateBy { it.id }
    }

    /** The stored pairings whose sealed key does not open right now: a write keeps them, so a failed read erases nothing. */
    private fun unopened(): List<JsonObject> {
        val raw = settings.string(PEERS, "").value.ifEmpty { return emptyList() }
        return (Json.parseToJsonElement(raw) as? JsonArray).orEmpty().filterIsInstance<JsonObject>().filter { o ->
            val key = o.stringOrNull("key")
            o.stringOrNull("id") != null && !key.isNullOrEmpty() && settings.unseal(key) == null
        }
    }

    private suspend fun save() {
        val kept = unopened().filter { it.stringOrNull("id") !in state.value }
        val json = buildJsonArray {
            state.value.values.forEach { p ->
                addJsonObject {
                    put("id", p.id)
                    put("name", p.name)
                    put("key", settings.seal(b64(p.key)))
                    if (p.signsBeacons) put("signs", true)
                    if (p.kind != DeviceKind.Unknown) put("kind", p.kind.wire())
                }
            }
            kept.forEach(::add)
        }
        settings.putString(PEERS, json.toString())
    }
}
