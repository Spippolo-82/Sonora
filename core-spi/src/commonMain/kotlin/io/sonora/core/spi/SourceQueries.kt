package io.sonora.core.spi

import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.playlists.PlaylistsFeature
import io.sonora.core.spi.playlists.SourcePlaylistList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import kotlin.reflect.KClass
import kotlin.reflect.safeCast
import kotlin.time.Duration.Companion.seconds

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

    /** Every source offering [type] that [include] accepts, asked with [query] together; one that fails answers with its error. */
    suspend fun <C : SourceCapability, R> fanOut(
        type: KClass<C>,
        include: (MusicSourceExtension) -> Boolean = { true },
        query: suspend (C) -> R,
    ): List<SourceAnswer<R>> = coroutineScope {
        offers(type).filter { include(it.source) }.map { offer -> async { answer(offer, query) } }.awaitAll()
    }

    /** As [fanOut], each answer as soon as its source gives it; collecting again asks again, cancelling stops every source. */
    fun <C : SourceCapability, R> fanOutEach(
        type: KClass<C>,
        include: (MusicSourceExtension) -> Boolean = { true },
        query: suspend (C) -> R,
    ): Flow<SourceAnswer<R>> = channelFlow {
        offers(type).filter { include(it.source) }.forEach { offer -> launch { send(answer(offer, query)) } }
    }

    suspend fun search(
        query: String,
        types: Set<MediaEntityType>,
        limit: Int,
        include: (MusicSourceExtension) -> Boolean = { true },
    ): List<SourceAnswer<SearchResults>> = fanOut(SearchableCapability::class, include) { it.search(query, types, limit) }

    fun searchEach(
        query: String,
        types: Set<MediaEntityType>,
        limit: Int,
        include: (MusicSourceExtension) -> Boolean = { true },
    ): Flow<SourceAnswer<SearchResults>> = fanOutEach(SearchableCapability::class, include) { it.search(query, types, limit) }

    suspend fun homeFeeds(include: (MusicSourceExtension) -> Boolean = { true }): List<SourceAnswer<List<HomeShelf>>> =
        fanOut(HomeFeedCapability::class, include) { it.homeFeed() }

    fun homeFeedsEach(include: (MusicSourceExtension) -> Boolean = { true }): Flow<SourceAnswer<List<HomeShelf>>> =
        fanOutEach(HomeFeedCapability::class, include) { it.homeFeed() }

    /** A source that does not answer within [SOURCE_TIMEOUT] answers with an error, so it holds back no other. */
    private suspend fun <C : SourceCapability, R> answer(offer: SourceOffer<C>, query: suspend (C) -> R): SourceAnswer<R> = try {
        withTimeoutOrNull(SOURCE_TIMEOUT) { SourceAnswer(offer.source, query(offer.capability), null) }
            ?: SourceAnswer(offer.source, null, IOException("the source gave no answer in $SOURCE_TIMEOUT"))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SourceAnswer(offer.source, null, e)
    }

    /** Null where no shell installed [PlaylistsFeature]. */
    suspend fun playlists(): SourcePlaylistList? = features.get<PlaylistsFeature>()?.sources?.playlists()

    private companion object {
        val SOURCE_TIMEOUT = 45.seconds
    }
}

inline fun <reified C : SourceCapability> SourceQueries.offers(): List<SourceOffer<C>> = offers(C::class)

inline fun <reified C : SourceCapability> SourceQueries.observeOffers(): Flow<List<MusicSourceExtension>> = observeOffers(C::class)
