package io.sonora.core

import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.spi.AppNavigator
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.MutablePlaybackEventStream
import io.sonora.core.spi.PlaybackEventStream
import io.sonora.core.spi.SourceQueries
import io.sonora.core.spi.SourceRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The v3 registries, one per process, built by the platform shell next to its `AppGraph`.
 * The navigator lives with the app's UI root instead, which [attach]es it while composed.
 */
class SonoraCoreContainer(
    val sources: SourceRegistry = SourceRegistry(),
    val features: FeatureRegistry = FeatureRegistry(),
    val uiExtensions: UiExtensionRegistry = UiExtensionRegistry(),
) {
    val queries: SourceQueries = SourceQueries(sources, features)

    internal val mutablePlaybackEvents = MutablePlaybackEventStream()

    val playbackEvents: PlaybackEventStream get() = mutablePlaybackEvents

    private val attachedNavigator = MutableStateFlow<AppNavigator?>(null)

    /** Null while no app UI is composed. */
    val navigator: StateFlow<AppNavigator?> = attachedNavigator.asStateFlow()

    /** Returns the detach, which leaves a navigator attached after this one in place. */
    fun attach(navigator: AppNavigator): () -> Unit {
        attachedNavigator.value = navigator
        return { attachedNavigator.compareAndSet(navigator, null) }
    }
}
