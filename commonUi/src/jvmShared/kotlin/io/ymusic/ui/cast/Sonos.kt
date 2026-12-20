package io.ymusic.ui.cast

import kmpcommon.log.Logger
import projectcommon.xml.XmlElement
import projectcommon.xml.parseXml
import java.io.IOException
import java.net.URI

/** A Sonos player the household shows as a room: [base] is its `http://host:1400`. */
internal class SonosRoom(val uuid: String, val name: String, val base: String) {
    val host: String get() = URI(base).host
}

/** Rooms playing as one; the [coordinator] is the member that takes the transport commands, and comes first. */
internal class SonosGroup(val coordinator: SonosRoom, val members: List<SonosRoom>) {
    val device: CastDevice
        get() = CastDevice("sonos:${coordinator.uuid}", members.joinToString(" + ") { it.name }, CastKind.Sonos, coordinator.host, SONOS_PORT, members.size)
}

/** The household's groups as the player at [base] knows them. Bonded speakers (pairs, surrounds) and bridges are no rooms. */
internal suspend fun sonosGroups(base: String, log: Logger?): List<SonosGroup> {
    val state = upnp("$base/ZoneGroupTopology/Control", TOPOLOGY, "GetZoneGroupState", emptyList()).childText("ZoneGroupState")
        ?: throw IOException("a Sonos player gave no group state")
    val document = parseXml(state)
    val groups = (document.child("ZoneGroupState") ?: document).child("ZoneGroups")?.all("ZoneGroup").orEmpty()
    return groups.mapNotNull { group ->
        val rooms = group.all("ZoneGroupMember").mapNotNull { member -> room(member, log) }
        val coordinator = rooms.firstOrNull { it.uuid == group.attributes["Coordinator"] } ?: return@mapNotNull null
        SonosGroup(coordinator, listOf(coordinator) + (rooms - coordinator).sortedBy { it.name.lowercase() })
    }.sortedBy { it.coordinator.name.lowercase() }
}

private fun room(member: XmlElement, log: Logger?): SonosRoom? {
    val attributes = member.attributes
    if (attributes["Invisible"] == "1" || attributes["IsZoneBridge"] == "1") return null
    val uuid = attributes["UUID"] ?: return null
    val location = attributes["Location"]?.takeIf { onLocalNetwork(it, log) } ?: return null
    val uri = URI(location)
    return SonosRoom(uuid, attributes["ZoneName"] ?: uri.host, "http://${uri.host}:${uri.port.takeIf { it > 0 } ?: SONOS_PORT}")
}

/**
 * Plays on a Sonos group through its coordinator's AVTransport, like any UPnP renderer; the group's volume, its
 * rooms and each room's volume are Sonos' own services.
 */
internal class SonosSession(
    group: SonosGroup,
    private val log: Logger?,
) : CastSession {
    override val device: CastDevice = group.device

    private var coordinator = group.coordinator
    private var transport = transportOf(coordinator)
    private var groups = listOf(group)

    private fun transportOf(room: SonosRoom) = DlnaSession(DlnaRenderer(device, room.base + AV_CONTROL, null), log)

    override suspend fun load(media: CastMedia, startMs: Long, play: Boolean) = transport.load(media, startMs, play)

    override suspend fun preload(media: CastMedia?): Boolean = transport.preload(media)

    override suspend fun play() = transport.play()

    override suspend fun pause() = transport.pause()

    override suspend fun seek(positionMs: Long) = transport.seek(positionMs)

    override suspend fun setVolume(level: Float) {
        groupVolume("SnapshotGroupVolume")
        groupVolume("SetGroupVolume", "DesiredVolume" to percent(level))
    }

    override suspend fun status(): CastStatus =
        transport.status().copy(volume = groupVolume("GetGroupVolume").childText("CurrentVolume")?.toIntOrNull()?.let { it / 100f })

    override suspend fun rooms(): List<CastRoom> {
        groups = sonosGroups(coordinator.base, log)
        val mine = groups.firstOrNull { it.coordinator.uuid == coordinator.uuid }?.members.orEmpty()
        return (mine + groups.flatMap { it.members }.filter { other -> mine.none { it.uuid == other.uuid } }.sortedBy { it.name.lowercase() })
            .map { room ->
                val joined = mine.any { it.uuid == room.uuid }
                CastRoom(room.uuid, room.name, joined, if (joined) volumeOf(room) else null)
            }
    }

    override suspend fun setRoomJoined(id: String, joined: Boolean) {
        val room = room(id) ?: return
        val mine = groups.firstOrNull { it.coordinator.uuid == coordinator.uuid }?.members.orEmpty()
        when {
            joined -> upnp(
                room.base + AV_CONTROL,
                AV_TRANSPORT,
                "SetAVTransportURI",
                instance("CurrentURI" to "x-rincon:${coordinator.uuid}", "CurrentURIMetaData" to ""),
            )
            id != coordinator.uuid -> upnp(room.base + AV_CONTROL, AV_TRANSPORT, "BecomeCoordinatorOfStandaloneGroup", instance())
            else -> {
                val next = mine.firstOrNull { it.uuid != id } ?: return
                upnp(room.base + AV_CONTROL, AV_TRANSPORT, "DelegateGroupCoordinationTo", instance("NewCoordinator" to next.uuid, "RejoinGroup" to "0"))
                coordinator = next
                transport = transportOf(next)
            }
        }
    }

    override suspend fun setRoomVolume(id: String, level: Float) {
        roomVolume(room(id) ?: return, "SetVolume", "DesiredVolume" to percent(level))
    }

    override suspend fun close() = transport.close()

    override suspend fun leave() = Unit

    private fun room(id: String): SonosRoom? = groups.flatMap { it.members }.firstOrNull { it.uuid == id }

    private suspend fun volumeOf(room: SonosRoom): Float? =
        roomVolume(room, "GetVolume").childText("CurrentVolume")?.toIntOrNull()?.let { it / 100f }

    private suspend fun roomVolume(room: SonosRoom, action: String, vararg args: Pair<String, String>): XmlElement =
        upnp(room.base + "/MediaRenderer/RenderingControl/Control", RENDERING, action, instance("Channel" to "Master", *args))

    private suspend fun groupVolume(action: String, vararg args: Pair<String, String>): XmlElement =
        upnp(coordinator.base + "/MediaRenderer/GroupRenderingControl/Control", GROUP_RENDERING, action, instance(*args))

    private fun instance(vararg args: Pair<String, String>) = listOf("InstanceID" to "0") + args

    private fun percent(level: Float) = "${(level.coerceIn(0f, 1f) * 100).toInt()}"

    private companion object {
        const val AV_CONTROL = "/MediaRenderer/AVTransport/Control"
        const val AV_TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:1"
        const val RENDERING = "urn:schemas-upnp-org:service:RenderingControl:1"
        const val GROUP_RENDERING = "urn:schemas-upnp-org:service:GroupRenderingControl:1"
    }
}

private const val TOPOLOGY = "urn:schemas-upnp-org:service:ZoneGroupTopology:1"
private const val SONOS_PORT = 1400
