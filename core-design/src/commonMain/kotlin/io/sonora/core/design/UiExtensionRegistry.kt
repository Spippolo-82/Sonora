package io.sonora.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlin.reflect.KClass

/** Every [UiExtensionSlot] registered by the active sources and features. */
class UiExtensionRegistry {
    private val slots = MutableStateFlow<List<UiExtensionSlot>>(emptyList())

    val all: StateFlow<List<UiExtensionSlot>> = slots.asStateFlow()

    /** Adds [slot], replacing a slot of the same type and id. */
    fun register(slot: UiExtensionSlot) = slots.update { list ->
        list.filterNot { it::class == slot::class && it.id == slot.id } + slot
    }

    fun unregister(slot: UiExtensionSlot) = slots.update { list -> list - slot }

    fun unregisterOwner(ownerId: String) = slots.update { list -> list.filterNot { it.ownerId == ownerId } }

    fun <T : UiExtensionSlot> slotsOf(type: KClass<T>): List<T> = select(type, slots.value)

    fun <T : UiExtensionSlot> observe(type: KClass<T>): Flow<List<T>> = slots.map { select(type, it) }.distinctUntilChanged()

    inline fun <reified T : UiExtensionSlot> slots(): List<T> = slotsOf(T::class)

    inline fun <reified T : UiExtensionSlot> observe(): Flow<List<T>> = observe(T::class)

    private fun <T : UiExtensionSlot> select(type: KClass<T>, list: List<UiExtensionSlot>): List<T> =
        list.mapNotNull { slot -> slot.takeIf(type::isInstance)?.let { type.castSlot(it) } }.sortedBy { it.order }
}

@Suppress("UNCHECKED_CAST")
private fun <T : UiExtensionSlot> KClass<T>.castSlot(slot: UiExtensionSlot): T = slot as T

@Composable
inline fun <reified T : UiExtensionSlot> UiExtensionRegistry.collectSlots(): State<List<T>> {
    val flow = remember(this) { observe<T>() }
    return flow.collectAsState(remember(this) { slots<T>() })
}
