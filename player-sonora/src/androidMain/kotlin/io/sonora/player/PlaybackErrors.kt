@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import io.ymusic.player.PlayerError
import java.io.EOFException
import java.io.FileNotFoundException

/** ExoPlayer needs a scheme; a bare path becomes `file://…`. */
internal fun String.toPlayableUri(): Uri =
    if (contains("://")) Uri.parse(this) else Uri.fromFile(java.io.File(this))

/** A stream reads this far ahead, so the car keeps playing through a stretch without signal. */
internal const val MIN_BUFFER_MS = 3 * 60_000
internal const val MAX_BUFFER_MS = 10 * 60_000

/** Caps the read-ahead in memory: ten minutes of 320 kbps audio fit, a lossless or video stream stops earlier. */
internal const val TARGET_BUFFER_BYTES = 48 * 1024 * 1024

/**
 * A lost connection is retried every few seconds for about ten minutes while the buffer plays on, so a stretch
 * without signal ends in a resume rather than an error; other failures keep the default handling.
 */
internal class PatientLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getMinimumLoadableRetryCount(dataType: Int): Int = Int.MAX_VALUE

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val count = loadErrorInfo.errorCount
        if (loadErrorInfo.exception.isNetworkLoss()) return if (count <= NETWORK_RETRIES) NETWORK_RETRY_MS else C.TIME_UNSET
        return if (count <= DEFAULT_RETRIES) super.getRetryDelayMsFor(loadErrorInfo) else C.TIME_UNSET
    }

    private fun Throwable.isNetworkLoss(): Boolean = generateSequence(this) { it.cause }.any {
        it is java.net.SocketException || it is java.net.SocketTimeoutException || it is java.net.UnknownHostException
    }

    private companion object {
        const val NETWORK_RETRY_MS = 3_000L
        const val NETWORK_RETRIES = 200
        const val DEFAULT_RETRIES = 3
    }
}

/** Audio buffered before a start begins; ExoPlayer waits for 1 s by default, which a network stream feels on every tap. */
internal const val START_BUFFER_MS = 500

/** The playlist slot [AndroidLocalPlayer.preload] fills with the next item. */
internal const val PRELOAD_INDEX = 1

internal fun sameUri(a: MediaItem, b: MediaItem): Boolean =
    a.localConfiguration?.uri == b.localConfiguration?.uri

internal fun PlaybackException.toPlayerError(): PlayerError {
    val detail = "$errorCodeName: $message"
    return when {
        isFileMissing() -> PlayerError(PlayerError.FILE_MISSING, detail, canRetry = false, cause = this)
        isAccessDenied() -> PlayerError(PlayerError.FOLDER_ACCESS_LOST, detail, canRetry = false, cause = this)
        isConnectionLost() -> PlayerError(PlayerError.CONNECTION_LOST, detail, cause = this)
        else -> PlayerError(localErrorCode(), detail, cause = this)
    }
}

internal fun PlaybackException.isAccessDenied(): Boolean =
    generateSequence<Throwable>(this) { it.cause }.any { it is SecurityException }

internal fun PlaybackException.isConnectionLost(): Boolean =
    errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
        errorCode in 2000..2999 &&
        generateSequence<Throwable>(this) { it.cause }.any {
            it is java.net.SocketException || it is java.net.SocketTimeoutException || it is java.net.UnknownHostException
        }

/** The data arrived and is not a song the phone can read, or ends before where the engine asked for more. */
internal fun PlaybackException.isUnreadable(): Boolean =
    errorCode in 3000..4999 || isCutShort()

/** The file ends before what its format announces; ExoPlayer has no code of its own for the parser running out of it. */
private fun PlaybackException.isCutShort(): Boolean =
    errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
        errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED && cause is EOFException

internal fun isText(contentType: String?): Boolean =
    contentType != null && (contentType.startsWith("text/", ignoreCase = true) || "json" in contentType.lowercase() || "xml" in contentType.lowercase())

internal fun PlaybackException.isFileMissing(): Boolean =
    errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
        generateSequence<Throwable>(this) { it.cause }.any { it is FileNotFoundException || it.isProviderFileNotFound() }

/** A provider's not-found failure as it crosses the binder: the cause is lost, only the exception type and message
 *  survive. Matches only the provider texts seen in reports, so an unrelated runtime failure keeps its code. */
internal fun Throwable.isProviderFileNotFound(): Boolean {
    val text = message ?: return false
    return when (this) {
        is IllegalArgumentException -> "FileNotFoundException" in text
        is IllegalStateException -> "File has no filepath" in text || "FileNotFoundException: No item at" in text
        else -> false
    }
}

/** ExoPlayer's error code ranges: 3xxx parsing, 4xxx decoding, 5xxx audio output. */
internal fun PlaybackException.localErrorCode(): String = when (errorCode) {
    in 4000..4999 -> "E61011"
    in 3000..3999 -> "E61012"
    in 5000..5999 -> "E61013"
    PlaybackException.ERROR_CODE_TIMEOUT -> "E61014"
    else -> if (isCutShort()) "E61012" else "E61010"
}
