package io.sonora.ui.eq

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.eq.HeadphoneMatch
import io.sonora.core.spi.eq.ParametricEqFeature
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.sonora.ui.widgets.SheetHeader
import io.sonora.ui.widgets.SheetSectionLabel
import io.sonora.ui.widgets.ToggleTile
import io.ymusic.ui.AppTextField
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.UiText
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resolve
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_back
import io.ymusic.ui.resources.eq_find_headphones
import io.ymusic.ui.resources.eq_find_label
import io.ymusic.ui.resources.eq_find_none
import io.ymusic.ui.resources.eq_find_note
import io.ymusic.ui.resources.eq_find_offline
import io.ymusic.ui.resources.eq_find_placeholder
import io.ymusic.ui.resources.eq_forget
import io.ymusic.ui.resources.eq_form_earbud
import io.ymusic.ui.resources.eq_form_in
import io.ymusic.ui.resources.eq_form_over
import io.ymusic.ui.resources.eq_measured_by
import io.ymusic.ui.resources.eq_per_output
import io.ymusic.ui.resources.eq_per_output_hint
import io.ymusic.ui.resources.eq_profiles_note
import io.ymusic.ui.resources.eq_profiles_now
import io.ymusic.ui.resources.eq_profiles_others
import io.ymusic.ui.resources.eq_profiles_title
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.NETWORK_CODE
import projectcommon.error.codedError

/** The search of a pair of headphones' measured correction; picking one fills the profile in use and goes back. */
@Composable
internal fun HeadphoneSearchPage(eq: ParametricEqFeature, onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<HeadphoneMatch>?>(null) }
    var failure by remember { mutableStateOf<UiText?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(query) {
        failure = null
        if (query.trim().length < 2) {
            results = null
            return@LaunchedEffect
        }
        delay(250)
        busy = true
        try {
            results = eq.searchHeadphones(query)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = e.autoEqFailure("E98101")
        } finally {
            busy = false
        }
    }
    SheetHeader(stringResource(Res.string.eq_find_headphones), icon = rememberVectorPainter(Symbols.Outlined.Headphones))
    AppTextField(
        query,
        { query = it },
        stringResource(Res.string.eq_find_label),
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        placeholder = stringResource(Res.string.eq_find_placeholder),
        autoFocus = true,
    )
    val found = results
    when {
        failure != null -> Text(failure!!.resolve(), style = ListTileSupportingStyle, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
        busy && found == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
        found != null && found.isEmpty() -> Text(stringResource(Res.string.eq_find_none), style = ListTileSupportingStyle, modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
        found != null -> SegmentedList(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            found.forEach { match ->
                val form = when (match.form) {
                    "over-ear" -> stringResource(Res.string.eq_form_over)
                    "in-ear" -> stringResource(Res.string.eq_form_in)
                    "earbud" -> stringResource(Res.string.eq_form_earbud)
                    else -> null
                }
                ListTile(
                    match.name,
                    supporting = listOfNotNull(form, stringResource(Res.string.eq_measured_by, match.source)).joinToString(" · "),
                    icon = Symbols.Outlined.Headphones,
                    onClick = {
                        if (!busy) {
                            scope.launch {
                                busy = true
                                try {
                                    eq.applyHeadphone(match)
                                    onBack()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    failure = e.autoEqFailure("E98102")
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                )
            }
        }
    }
    Text(stringResource(Res.string.eq_find_note), style = ListTileSupportingStyle, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
    BackButton(onBack)
}

/** The outputs met so far, each with its equalizer, and the switch that gives every output its own. */
@Composable
internal fun OutputProfilesPage(eq: ParametricEqUi, onBack: () -> Unit) {
    val state = eq.state
    SheetHeader(stringResource(Res.string.eq_profiles_title), icon = rememberVectorPainter(Symbols.Outlined.Devices))
    SegmentedList(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        ToggleTile(
            stringResource(Res.string.eq_per_output),
            state.perOutput,
            eq.feature::setPerOutput,
            supporting = stringResource(Res.string.eq_per_output_hint),
        )
    }
    if (state.perOutput) {
        SheetSectionLabel(stringResource(Res.string.eq_profiles_now))
        SegmentedList(Modifier.padding(horizontal = 16.dp)) {
            ListTile(outputName(state.output), supporting = profileSummary(state.profile), icon = outputIcon(state.output))
        }
        val others = state.known.filter { it.output.id != state.output.id }
        if (others.isNotEmpty()) {
            SheetSectionLabel(stringResource(Res.string.eq_profiles_others))
            SegmentedList(Modifier.padding(horizontal = 16.dp)) {
                others.forEach { (output, profile) ->
                    val name = outputName(output)
                    ListTile(
                        name,
                        supporting = profileSummary(profile),
                        icon = outputIcon(output),
                        trailing = {
                            IconButton(onClick = { eq.feature.forget(output.id) }) {
                                Icon(Symbols.Outlined.Delete, stringResource(Res.string.eq_forget, name), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                    )
                }
            }
        }
        Text(stringResource(Res.string.eq_profiles_note), style = ListTileSupportingStyle, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
    }
    BackButton(onBack)
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp)) {
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(Res.string.cd_back)) }
    }
}

/** The network as its own message; anything else as its own code or, lacking one, [code]. */
private fun Throwable.autoEqFailure(code: String): UiText {
    val coded = codedError()?.code
    return if (coded == NETWORK_CODE) UiText.Resource(Res.string.eq_find_offline) else errorText(coded ?: code)
}
