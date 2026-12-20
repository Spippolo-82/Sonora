package io.ymusic.ui.cast

import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The rooms of a multi-room session, read again every few seconds while it is open. */
internal class CastRooms(private val log: Logger?) {
    private val _rooms = MutableStateFlow<List<CastRoom>>(emptyList())
    val rooms: StateFlow<List<CastRoom>> = _rooms.asStateFlow()

    /** Returns at once for a session without rooms; otherwise runs until cancelled. */
    suspend fun follow(session: CastSession) {
        try {
            while (true) {
                try {
                    _rooms.value = session.rooms()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.log(Logger.Level.INFO, "reading the cast device's rooms failed; trying again", e)
                }
                if (_rooms.value.isEmpty()) return
                delay(POLL_MS)
            }
        } finally {
            _rooms.value = emptyList()
        }
    }

    suspend fun refresh(session: CastSession) {
        _rooms.value = session.rooms()
    }

    fun showVolume(id: String, level: Float) {
        _rooms.update { rooms -> rooms.map { if (it.id == id) it.copy(volume = level) else it } }
    }

    private companion object {
        const val POLL_MS = 3_000L
    }
}
