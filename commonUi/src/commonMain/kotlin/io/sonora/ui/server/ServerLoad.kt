package io.sonora.ui.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_back
import io.ymusic.ui.resources.nd_empty
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.server.errorText
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A load per [key]: null while it runs, then its result; [retry] runs it again. */
internal class LoadState<T>(val result: Result<T>?, val retry: () -> Unit)

@Composable
internal fun <T> rememberLoad(key: Any, load: suspend () -> T): LoadState<T> {
    var attempt by remember(key) { mutableStateOf(0) }
    var result by remember(key) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(key, attempt) {
        result = null
        result = try {
            Result.success(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    return LoadState(result) { attempt++ }
}

@Composable
internal fun BackBar(onBack: () -> Unit) {
    IconButton(onClick = onBack, modifier = Modifier.padding(4.dp)) {
        Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nd_back))
    }
}

@Composable
internal fun DetailHeader(title: String, subtitle: String?, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nd_back)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** Runs [load] once per [key] and shows a spinner, the error with Retry, or [content]. */
@Composable
internal fun <T> Loaded(key: Any, load: suspend () -> T, content: @Composable (T) -> Unit) {
    var attempt by remember(key) { mutableStateOf(0) }
    var result by remember(key) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(key, attempt) {
        result = null
        result = try {
            Result.success(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val current = result
    when {
        current == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
        current.isFailure -> ErrorBox(errorText(current.exceptionOrNull()!!)) { attempt++ }
        else -> content(current.getOrThrow())
    }
}

@Composable
internal fun ErrorBox(message: StringResource, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(stringResource(message))
        Spacer(Modifier.size(8.dp))
        OutlinedButton(onClick = onRetry) { Text(stringResource(Res.string.nd_retry)) }
    }
}

@Composable
internal fun Empty() {
    io.ymusic.ui.EmptyState(message = stringResource(Res.string.nd_empty), onReload = null)
}
