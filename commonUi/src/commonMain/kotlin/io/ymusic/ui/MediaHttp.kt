package io.ymusic.ui

import kmphttp.KmpHttpClient
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.seconds

/** The client for media the app reaches over http(s) itself: WebDAV folders, cast probes, wiki lookups. */
internal val mediaHttp: KmpHttpClient by lazy {
    projectcommon.net.SharedHttp.client {
        defaultExecuteTimeout = 30.seconds
        interceptors += projectcommon.net.HostCredentials.interceptor
        interceptors += projectcommon.net.ByteRangeFragment.interceptor
    }
}

internal val lenientJson = Json { ignoreUnknownKeys = true }
