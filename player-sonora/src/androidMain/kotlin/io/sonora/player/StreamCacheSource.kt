@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import java.io.IOException

/** Reads the songs [streams] knows through the cache, asking [songs] for what is missing, and the rest from [direct]. */
internal class StreamCacheSource(
    private val streams: StreamCache,
    private val direct: DataSource,
    private val songs: DataSource.Factory,
) : DataSource {
    class Factory(
        private val streams: StreamCache,
        private val direct: DataSource.Factory,
        private val songs: DataSource.Factory,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = StreamCacheSource(streams, direct.createDataSource(), songs)
    }

    private val listeners = ArrayList<TransferListener>()
    private var active: DataSource? = null

    private val cached = lazy {
        CacheDataSource.Factory()
            .setCache(streams.store)
            .setUpstreamDataSourceFactory { KeptSongSource(streams.store, songs.createDataSource()) }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .setEventListener(streams)
            .createDataSource()
            .also { source -> listeners.forEach(source::addTransferListener) }
    }

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        direct.addTransferListener(transferListener)
        if (cached.isInitialized()) cached.value.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val key = streams.keyOf(dataSpec.uri)
        val source = if (key == null) direct else cached.value
        active = source
        return source.open(if (key == null) dataSpec else dataSpec.buildUpon().setKey(key).build())
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = checkNotNull(active).read(buffer, offset, length)

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders.orEmpty()

    override fun close() {
        val source = active
        active = null
        source?.close()
    }
}

/**
 * What the cache asks the server for. It hides where the request was redirected to, which the cache would write to
 * disk with the account's token, and refuses to complete a song whose file has changed on the server since.
 */
private class KeptSongSource(private val cache: Cache, private val source: DataSource) : DataSource by source {
    private var requested: Uri? = null

    override fun open(dataSpec: DataSpec): Long {
        val length = source.open(dataSpec)
        requested = dataSpec.uri
        val key = dataSpec.key ?: return length
        val kept = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        val now = responseHeaders.entries.firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
            ?.value?.firstOrNull()?.substringAfterLast('/')?.toLongOrNull()
        if (kept != C.LENGTH_UNSET.toLong() && now != null && now != kept) {
            cache.removeResource(key)
            throw IOException("the song's file changed on the server: $kept bytes kept of, $now now")
        }
        return length
    }

    override fun getUri(): Uri? = requested

    // A Java default method: delegation leaves it out.
    override fun getResponseHeaders(): Map<String, List<String>> = source.responseHeaders

    override fun close() {
        requested = null
        source.close()
    }
}
