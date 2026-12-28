package io.ymusic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.eq.EqOutputHeader
import io.sonora.ui.eq.EqPage
import io.sonora.ui.eq.EqPausedSheet
import io.sonora.ui.eq.ParametricEqSheet
import io.sonora.ui.eq.rememberEqPaused
import io.sonora.ui.eq.rememberParametricEq
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.sonora.ui.widgets.ListTileTitleStyle
import io.sonora.ui.widgets.SheetHeader
import io.sonora.ui.widgets.SonoraSheet
import io.sonora.ui.widgets.SonoraSlider
import io.ymusic.settings.AppSettings
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.a11y_eq_preamp
import io.ymusic.ui.resources.settings_system_audio_fx
import io.ymusic.ui.resources.settings_system_audio_fx_hint
import io.ymusic.ui.resources.sound_bass
import io.ymusic.ui.resources.sound_db
import io.ymusic.ui.resources.sound_eq
import io.ymusic.ui.resources.sound_eq_band
import io.ymusic.ui.resources.sound_eq_hint
import io.ymusic.ui.resources.sound_ok
import io.ymusic.ui.resources.sound_preset_bass
import io.ymusic.ui.resources.sound_preset_classical
import io.ymusic.ui.resources.sound_preset_custom
import io.ymusic.ui.resources.sound_preset_electronic
import io.ymusic.ui.resources.sound_preset_flat
import io.ymusic.ui.resources.sound_preset_jazz
import io.ymusic.ui.resources.sound_preset_pop
import io.ymusic.ui.resources.sound_preset_rock
import io.ymusic.ui.resources.sound_preset_treble
import io.ymusic.ui.resources.sound_preset_voice
import io.ymusic.ui.resources.sound_reset
import io.ymusic.ui.resources.sound_virtualizer_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

private val EQ_HZ = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
private const val EQ_MAX_DB = 12f
private const val BASS_MAX_DB = 12f
private const val VIRTUALIZER_MIN = 0.5f
private const val VIRTUALIZER_MAX = 2f
private const val VIRTUALIZER_STEPS_PER_UNIT = 20f

/** Two linear halves, so the neutral 1× sits at the knob's top. */
private fun virtualizerFraction(width: Float): Float =
    if (width <= 1f) {
        (width - VIRTUALIZER_MIN) / (1f - VIRTUALIZER_MIN) / 2f
    } else {
        0.5f + (width - 1f) / (VIRTUALIZER_MAX - 1f) / 2f
    }

private fun virtualizerWidth(fraction: Float): Float {
    val width = if (fraction <= 0.5f) {
        VIRTUALIZER_MIN + fraction * 2f * (1f - VIRTUALIZER_MIN)
    } else {
        1f + (fraction - 0.5f) * 2f * (VIRTUALIZER_MAX - 1f)
    }
    return (width * VIRTUALIZER_STEPS_PER_UNIT).roundToInt() / VIRTUALIZER_STEPS_PER_UNIT
}

private val FaderBankCorner = 20.dp
private val FaderHeight = 180.dp
private val FaderTrackWidth = 12.dp
private val MasterColumnWidth = 40.dp
private val MasterTrackWidth = 12.dp
private val HandleHeight = 4.dp
private const val PRE_INDEX = -1
private const val DISABLED_ALPHA = 0.45f

private data class EqPreset(val label: StringResource, val bands: List<Float>)

private val EQ_PRESETS = listOf(
    EqPreset(Res.string.sound_preset_flat, List(10) { 0f }),
    EqPreset(Res.string.sound_preset_bass, listOf(6f, 5f, 3f, 1f, 0f, 0f, 0f, 0f, 0f, 0f)),
    EqPreset(Res.string.sound_preset_treble, listOf(0f, 0f, 0f, 0f, 0f, 0f, 1f, 3f, 5f, 6f)),
    EqPreset(Res.string.sound_preset_voice, listOf(-4f, -3f, -1f, 1f, 3f, 4f, 3f, 1f, 0f, -1f)),
    EqPreset(Res.string.sound_preset_jazz, listOf(4f, 3f, 1f, 2f, -2f, -2f, 0f, 1f, 3f, 4f)),
    EqPreset(Res.string.sound_preset_rock, listOf(5f, 4f, 3f, 1f, -1f, -1f, 1f, 3f, 4f, 5f)),
    EqPreset(Res.string.sound_preset_pop, listOf(-1f, 2f, 4f, 4f, 1f, -1f, -2f, -2f, 1f, 2f)),
    EqPreset(Res.string.sound_preset_classical, listOf(5f, 4f, 3f, 2f, -1f, -1f, 0f, 2f, 3f, 4f)),
    EqPreset(Res.string.sound_preset_electronic, listOf(4f, 3f, 1f, 0f, -2f, 2f, 1f, 2f, 3f, 4f)),
)

/**
 * Equalizer: preset chips, a bank of ten faders, and bass / virtualizer sliders.
 * On shells that support it, a "Use system sound effects" switch heads it; the controls are read-only and dimmed
 * while [io.ymusic.player.PlaybackConfig.inAppAudioFx] is off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EqualizerFxSheet(graph: AppGraph, onDismiss: () -> Unit) {
    if (rememberEqPaused(graph)) {
        EqPausedSheet(graph, onDismiss)
        return
    }
    val player = graph.player
    val config by player.config.collectAsStateWithLifecycle()
    val enabled = config.inAppAudioFx
    val bands = List(EQ_HZ.size) { config.eqBands.getOrElse(it) { 0f } }
    val controls = if (enabled) Modifier else Modifier.alpha(DISABLED_ALPHA)
    val match = EQ_PRESETS.firstOrNull { bandsMatch(bands, it.bands) }
    val parametric = rememberParametricEq(graph).takeIf { enabled }
    var eqPage by remember { mutableStateOf(EqPage.Main) }
    if (parametric != null && (parametric.state.profile.parametric || eqPage != EqPage.Main)) {
        ParametricEqSheet(parametric, eqPage, { eqPage = it }, onDismiss)
        return
    }
    SonoraSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            SheetHeader(
                stringResource(Res.string.sound_eq),
                if (enabled) stringResource(Res.string.sound_eq_hint) else null,
                icon = rememberVectorPainter(Symbols.Outlined.Equalizer),
            )
            if (graph.systemAudioEffects) {
                SegmentedList(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ToggleRow(graph, AppSettings.systemAudioEffects, Res.string.settings_system_audio_fx, Res.string.settings_system_audio_fx_hint)
                }
            }
            if (parametric != null) EqOutputHeader(parametric, onProfiles = { eqPage = EqPage.Profiles })
            if (enabled) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    items(EQ_PRESETS) { preset ->
                        AppChip(stringResource(preset.label), selected = preset == match) { player.setEqBands(preset.bands) }
                    }
                }
            }
            FaderBank(
                preamp = config.preampDb,
                bands = bands,
                enabled = enabled,
                onPreampChange = { player.setPreamp(it) },
                onBandChange = { index, db -> player.setEqBands(bands.toMutableList().also { it[index] = db }) },
                modifier = controls.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            SegmentedList(controls.padding(horizontal = 16.dp, vertical = 8.dp)) {
                SliderTile(
                    stringResource(Res.string.sound_bass),
                    stringResource(Res.string.sound_db, dbLabel(config.bassBoostDb)),
                    value = config.bassBoostDb,
                    range = -BASS_MAX_DB..BASS_MAX_DB,
                    steps = 0,
                    enabled = enabled,
                ) { player.setBassBoost(it.roundToInt().toFloat()) }
                SliderTile(
                    stringResource(Res.string.sound_virtualizer_title),
                    "${trimFloat(config.virtualizer)}×",
                    value = virtualizerFraction(config.virtualizer),
                    range = 0f..1f,
                    steps = 0,
                    enabled = enabled,
                ) { player.setVirtualizer(virtualizerWidth(it)) }
            }
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (enabled) {
                    FilledTonalButton(
                        onClick = {
                            player.setEqBands(List(EQ_HZ.size) { 0f })
                            player.setBassBoost(0f)
                            player.setVirtualizer(1f)
                            player.setPreamp(0f)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    ) { Text(stringResource(Res.string.sound_reset)) }
                }
                Button(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text(stringResource(Res.string.sound_ok)) }
            }
        }
    }
}

/** A tile with its title and value over a slider. */
@Composable
internal fun SliderTile(
    title: String,
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
        Row {
            Text(title, style = ListTileTitleStyle, modifier = Modifier.weight(1f))
            Text(label, style = ListTileSupportingStyle)
        }
        SonoraSlider(value = value, onValueChange = onChange, enabled = enabled, valueRange = range, steps = steps)
    }
}

/**
 * A mixing-desk bank over a ±12 dB scale: the PRE master fader (the level going into the equalizer) on the
 * left, then the ten band faders, each filled from the 0 dB line to its value. Press anywhere in a fader's
 * column and drag vertically to set it (whole-dB steps); the held fader's cap glows and its labels light up.
 */
@Composable
internal fun FaderBank(
    preamp: Float,
    bands: List<Float>,
    enabled: Boolean,
    onPreampChange: (db: Float) -> Unit,
    onBandChange: (index: Int, db: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val master = MaterialTheme.colorScheme.onSurfaceVariant
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val rule = DesignColors.OutlineSoft
    val changeBand by rememberUpdatedState(onBandChange)
    val changePreamp by rememberUpdatedState(onPreampChange)
    val isEnabled by rememberUpdatedState(enabled)
    // The held fader: PRE_INDEX for the master, else a band index.
    var active by remember { mutableStateOf<Int?>(null) }
    var focusedFader by remember { mutableStateOf<Int?>(null) }
    val lit = active ?: focusedFader
    val density = LocalDensity.current
    val inset = with(density) { HandleHeight.toPx() / 2 + 2.dp.toPx() }
    val masterWidth = with(density) { MasterColumnWidth.toPx() }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FaderBankCorner))
            .background(DesignColors.SettingsCard)
            .padding(horizontal = DesignSpacing.Space4, vertical = DesignSpacing.Space16),
    ) {
        FaderLabels(
            master = dbLabel(preamp),
            masterColor = if (preamp == 0f && lit != PRE_INDEX) DesignColors.InkSecondary else master,
            bands = bands.mapIndexed { i, db -> dbLabel(db) to (if (db == 0f && i != lit) DesignColors.InkSecondary else accent) },
            bold = true,
            modifier = Modifier.a11ySilent(),
        )
        BoxWithConstraints(Modifier.fillMaxWidth().height(FaderHeight).padding(top = DesignSpacing.Space8)) {
            val height = constraints.maxHeight.toFloat()
            fun yOf(db: Float) = inset + (EQ_MAX_DB - db) / (2 * EQ_MAX_DB) * (height - 2 * inset)
            fun dbAt(y: Float) = ((1f - (y - inset) / (height - 2 * inset)) * 2 * EQ_MAX_DB - EQ_MAX_DB)
                .coerceIn(-EQ_MAX_DB, EQ_MAX_DB).roundToInt().toFloat()
            Canvas(
                Modifier.fillMaxSize().pointerInput(bands.size, height) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (!isEnabled) return@awaitEachGesture
                        val bandWidth = (size.width - masterWidth) / bands.size
                        val index = if (down.position.x < masterWidth) {
                            PRE_INDEX
                        } else {
                            ((down.position.x - masterWidth) / bandWidth).toInt().coerceIn(0, bands.lastIndex)
                        }
                        fun set(y: Float) = if (index == PRE_INDEX) changePreamp(dbAt(y)) else changeBand(index, dbAt(y))
                        active = index
                        down.consume()
                        set(down.position.y)
                        drag(down.id) { move ->
                            set(move.position.y)
                            move.consume()
                        }
                        active = null
                    }
                },
            ) {
                val bandWidth = (size.width - masterWidth) / bands.size
                val zero = yOf(0f)
                drawLine(rule, Offset(masterWidth, zero), Offset(size.width, zero), strokeWidth = 1.5.dp.toPx())
                listOf(EQ_MAX_DB, -EQ_MAX_DB).forEach { db ->
                    drawLine(rule.copy(alpha = 0.5f), Offset(masterWidth, yOf(db)), Offset(size.width, yOf(db)), strokeWidth = 1.dp.toPx())
                }
                drawLine(rule, Offset(masterWidth, 0f), Offset(masterWidth, size.height), strokeWidth = 1.dp.toPx())
                drawFader(masterWidth / 2, preamp, ::yOf, track, master, MasterTrackWidth.toPx(), if (lit == PRE_INDEX) master.copy(alpha = 0.2f) else null)
                bands.forEachIndexed { i, db ->
                    drawFader(masterWidth + bandWidth * (i + 0.5f), db, ::yOf, track, accent, FaderTrackWidth.toPx(), if (i == lit) accent.copy(alpha = 0.25f) else null)
                }
            }
            // Left to right like the canvas it overlays, in every locale.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxSize()) {
                    val focusChanged = { index: Int, focused: Boolean ->
                        if (focused) focusedFader = index else if (focusedFader == index) focusedFader = null
                    }
                    FaderTarget(
                        Modifier.width(MasterColumnWidth),
                        stringResource(Res.string.a11y_eq_preamp),
                        stringResource(Res.string.sound_db, dbLabel(preamp)),
                        preamp,
                        enabled,
                        onFocus = { focusChanged(PRE_INDEX, it) },
                        onSet = onPreampChange,
                    )
                    bands.forEachIndexed { i, db ->
                        FaderTarget(
                            Modifier.weight(1f),
                            null,
                            stringResource(Res.string.sound_eq_band, EQ_HZ[i], db.roundToInt()),
                            db,
                            enabled,
                            onFocus = { focusChanged(i, it) },
                            onSet = { onBandChange(i, it) },
                        )
                    }
                }
            }
        }
        FaderLabels(
            master = "PRE",
            masterColor = if (lit == PRE_INDEX) master else DesignColors.InkMuted,
            bands = EQ_HZ.mapIndexed { i, hz -> hz to (if (i == lit) accent else DesignColors.InkSecondary) },
            bold = false,
            boldIndex = lit,
            modifier = Modifier.padding(top = DesignSpacing.Space8).a11ySilent(),
        )
    }
}

/** A fader's column as screen readers and the keyboard reach it; drags stay with the bank's canvas
 *  underneath, which this node lets through. Up/Down step a whole dB. */
@Composable
private fun FaderTarget(
    modifier: Modifier,
    label: String?,
    value: String,
    db: Float,
    enabled: Boolean,
    onFocus: (Boolean) -> Unit,
    onSet: (db: Float) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusChanged by rememberUpdatedState(onFocus)
    LaunchedEffect(focused) { focusChanged(focused) }
    Box(
        modifier.fillMaxHeight().adjustable(
            label,
            value,
            (db + EQ_MAX_DB) / (2 * EQ_MAX_DB),
            1f / (2 * EQ_MAX_DB),
            enabled,
            interaction,
            vertical = true,
        ) { f -> onSet((f * 2 * EQ_MAX_DB - EQ_MAX_DB).roundToInt().toFloat()) },
    )
}

/** One label row aligned with the fader columns: [master] over the PRE column, then one per band. */
@Composable
private fun FaderLabels(
    master: String,
    masterColor: Color,
    bands: List<Pair<String, Color>>,
    bold: Boolean,
    boldIndex: Int? = null,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth()) {
        Text(
            master,
            style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = masterColor),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(MasterColumnWidth),
        )
        bands.forEachIndexed { i, (text, color) ->
            Text(
                text,
                style = TextStyle(
                    fontSize = 10.sp,
                    fontWeight = if (bold || i == boldIndex) FontWeight.Bold else FontWeight.Normal,
                    color = color,
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun DrawScope.drawFader(x: Float, db: Float, yOf: (Float) -> Float, track: Color, fill: Color, trackWidth: Float, glow: Color?) {
    val radius = CornerRadius(trackWidth / 2)
    val top = yOf(EQ_MAX_DB)
    val bottom = yOf(-EQ_MAX_DB)
    val y = yOf(db)
    drawRoundRect(track, Offset(x - trackWidth / 2, top), Size(trackWidth, bottom - top), radius)
    if (glow != null) drawCircle(glow, trackWidth * 1.4f, Offset(x, y))
    drawRoundRect(fill, Offset(x - trackWidth / 2, y), Size(trackWidth, bottom - y), radius)
    val handle = Size(trackWidth + 8.dp.toPx(), 4.dp.toPx())
    drawRoundRect(fill, Offset(x - handle.width / 2, y - handle.height / 2), handle, CornerRadius(handle.height / 2))
}

private fun dbLabel(db: Float): String {
    val value = db.roundToInt()
    return when {
        value > 0 -> "+$value"
        value < 0 -> "−${-value}"
        else -> "0"
    }
}

internal fun eqPresetLabel(eqBands: List<Float>): StringResource {
    val bands = List(EQ_HZ.size) { eqBands.getOrElse(it) { 0f } }
    return EQ_PRESETS.firstOrNull { bandsMatch(bands, it.bands) }?.label ?: Res.string.sound_preset_custom
}

private fun bandsMatch(a: List<Float>, b: List<Float>): Boolean =
    a.size == b.size && a.indices.all { abs(a[it] - b[it]) < 0.2f }
