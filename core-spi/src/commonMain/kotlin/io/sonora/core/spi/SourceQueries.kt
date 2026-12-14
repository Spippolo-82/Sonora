package io.sonora.core.spi

import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.playlists.PlaylistsFeature
import io.sonora.core.spi.playlists.SourcePlaylistList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.reflect.KClass
import kotlin.reflect.safeCast

/** One source's answer to a [SourceQueries] fan-out: [value] when it answered, else the [error] it failed with. */
class SourceAnswer<out T>(val source: MusicSourceExtension, val value: T?, val error: Exception?)

/** A registered source and one of its capabilities. */
class SourceOffer<out C : SourceCapability>(val source: MusicSourceExtension, val capability: C)

/**
 * Asks every registered source offering a capability at once. A source the user switched off registers without its
 * browsing capabilities and one not set up is not registered, so neither is ever asked. Every source is asked
 * concurrently on the caller's dispatcher; the capabilities' own calls are main-safe.
 */
class SourceQueries(private val sources: SourceRegistry, private val features: FeatureRegistry) {
    fun isRegistered(sourceType: String, id: String): Boolean = sources[sourceType, id] != null

    fun registered(sourceType: String): List<MusicSourceExtension> = sources.activeSources.value.filter { it.sourceType == sourceType }

    /** In registration order. */
    fun <C : SourceCapability> offers(type: KClass<C>): List<SourceOffer<C>> = sources.activeSources.value.mapNotNull { source ->
        source.capabilities.firstNotNullOfOrNull { capability -> type.safeCast(capability) }?.let { SourceOffer(source, it) }
    }

    fun <C : SourceCapability> observeOffers(type: KClass<C>): Flow<List<MusicSourceExtension>> = sources.activeSources
        .map { list -> list.filter { source -> source.capabilities.any { type.isInstance(it) } } }
        .distinctUntilChanged()

    /** Every source offering [type], asked with [query] together; one that fails answers with its error. */
    suspend fun <C : SourceCapability, R> fanOut(type: KClass<C>, query: suspend (C) -> R): List<SourceAnswer<R>> = coroutineScope {
        offers(type).map { offer ->
            async {
                try {
                    SourceAnswer(offer.source, query(offer.capability), null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SourceAnswer(offer.source, null, e)
                }
            }
        }.awaitAll()
    }

    suspend fun search(query: String, types: Set<MediaEntityType>, limit: Int): List<SourceAnswer<SearchResults>> =
        fanOut(SearchableCapability::class) { it.search(query, types, limit) }

    suspend fun homeFeeds(): List<SourceAnswer<List<HomeShelf>>> = fanOut(HomeFeedCapability::class) { it.homeFeed() }

    /** Null where no shell installed [PlaylistsFeature]. */
    suspend fun playlists(): SourcePlaylistList? = features.get<PlaylistsFeature>()?.sources?.playlists()
}

inline fun <reified C : SourceCapability> SourceQueries.offers(): List<SourceOffer<C>> = offers(C::class)

inline fun <reified C : SourceCapability> SourceQueries.observeOffers(): Flow<List<MusicSourceExtension>> = observeOffers(C::class)
