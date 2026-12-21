package io.sonora.feature.eq

import io.sonora.core.spi.eq.AudioOutput
import io.sonora.core.spi.eq.AudioOutputKind
import io.sonora.core.spi.eq.Crossfeed
import io.sonora.core.spi.eq.EqCurve
import io.sonora.core.spi.eq.EqFilter
import io.sonora.core.spi.eq.EqFilterType
import io.sonora.core.spi.eq.EqOutputProfile
import io.sonora.core.spi.eq.EqProfile
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.put

/** The profiles as the settings keep them: a JSON array, one entry per output plus the shared one. */
internal fun encodeProfiles(profiles: Collection<EqOutputProfile>): String = buildJsonArray {
    profiles.forEach { (output, profile) ->
        add(
            buildJsonObject {
                put("id", output.id)
                put("name", output.name)
                put("kind", output.kind.name)
                put("parametric", profile.parametric)
                put("preamp", profile.curve.preampDb)
                put(
                    "filters",
                    buildJsonArray {
                        profile.curve.filters.forEach {
                            add(
                                buildJsonObject {
                                    put("type", it.type.name)
                                    put("hz", it.frequencyHz)
                                    put("db", it.gainDb)
                                    put("q", it.q)
                                },
                            )
                        }
                    },
                )
                profile.headphone?.let { put("headphone", it) }
                put("edited", profile.edited)
                if (profile.crossfeed != Crossfeed.Off) put("crossfeed", profile.crossfeed.name)
                profile.bands?.let { bands -> put("bands", buildJsonArray { bands.forEach { add(JsonPrimitive(it)) } }) }
            },
        )
    }
}.toString()

/** Throws [SerializationException] for text that is not JSON; entries that lack an id are left out. */
internal fun decodeProfiles(text: String): Map<String, EqOutputProfile> {
    if (text.isBlank()) return emptyMap()
    val root = Json.parseToJsonElement(text) as? JsonArray ?: throw SerializationException("the equalizer profiles are not a JSON array")
    return root.mapNotNull { entry ->
        val obj = entry as? JsonObject ?: return@mapNotNull null
        val id = obj.text("id") ?: return@mapNotNull null
        val kind = AudioOutputKind.entries.firstOrNull { it.name == obj.text("kind") } ?: AudioOutputKind.Other
        val filters = (obj["filters"] as? JsonArray).orEmpty().mapNotNull { f ->
            val filter = f as? JsonObject ?: return@mapNotNull null
            val type = EqFilterType.entries.firstOrNull { it.name == filter.text("type") } ?: return@mapNotNull null
            EqFilter(type, filter.number("hz") ?: return@mapNotNull null, filter.number("db") ?: 0f, filter.number("q") ?: 1f)
        }
        EqOutputProfile(
            AudioOutput(id, obj.text("name").orEmpty(), kind),
            EqProfile(
                parametric = (obj["parametric"] as? JsonPrimitive)?.booleanOrNull ?: false,
                curve = EqCurve(filters, obj.number("preamp") ?: 0f),
                headphone = obj.text("headphone"),
                edited = (obj["edited"] as? JsonPrimitive)?.booleanOrNull ?: false,
                bands = (obj["bands"] as? JsonArray)?.map { (it as? JsonPrimitive)?.floatOrNull ?: 0f },
                crossfeed = Crossfeed.entries.firstOrNull { it.name == obj.text("crossfeed") } ?: Crossfeed.Off,
            ),
        )
    }.associateBy { it.output.id }
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.number(key: String): Float? = (this[key] as? JsonPrimitive)?.floatOrNull
