package io.sonora.core.spi

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlin.reflect.KClass
import kotlin.reflect.safeCast

/** An optional app feature a platform shell may or may not provide, looked up by its interface type. */
interface AppFeatureComponent

class FeatureRegistry {
    private val features = MutableStateFlow<Map<KClass<*>, AppFeatureComponent>>(emptyMap())

    fun <T : AppFeatureComponent> install(type: KClass<T>, component: T) = features.update { it + (type to component) }

    fun uninstall(type: KClass<out AppFeatureComponent>) = features.update { it - type }

    fun <T : AppFeatureComponent> get(type: KClass<T>): T? = type.safeCast(features.value[type])

    fun <T : AppFeatureComponent> observe(type: KClass<T>): Flow<T?> = features.map { type.safeCast(it[type]) }.distinctUntilChanged()

    inline fun <reified T : AppFeatureComponent> install(component: T) = install(T::class, component)

    inline fun <reified T : AppFeatureComponent> get(): T? = get(T::class)

    inline fun <reified T : AppFeatureComponent> observe(): Flow<T?> = observe(T::class)
}
