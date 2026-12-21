package io.sonora.feature.eq

import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.eq.AudioOutput
import io.sonora.core.spi.eq.AudioOutputKind
import io.sonora.core.spi.eq.Crossfeed
import io.sonora.core.spi.eq.EqCurve
import io.sonora.core.spi.eq.EqOutputProfile
import io.sonora.core.spi.eq.EqProfile
import io.sonora.core.spi.eq.EqState
import io.sonora.core.spi.eq.HeadphoneMatch
import io.sonora.core.spi.eq.ParametricEqFeature
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import okio.FileSystem
import okio.Path
import projectcommon.net.SharedHttp

/**
 * Installs the parametric equalizer for a shell whose engine takes a curve through [apply] (null: no curve), a
 * crossfeed level through [applyCrossfeed], and names the output in use through [outputs]. [dir] keeps the list of headphone corrections.
 */
fun installParametricEq(
    features: FeatureRegistry,
    settings: SettingsStore,
    scope: CoroutineScope,
    outputs: Flow<AudioOutput>,
    apply: (EqCurve?) -> Unit,
    applyCrossfeed: (Crossfeed) -> Unit,
    fileSystem: FileSystem,
    dir: Path,
    log: Logger?,
) {
    val stored = try {
        decodeProfiles(settings.flow(AppSettings.eqProfiles).value)
    } catch (e: SerializationException) {
        log?.fork("eq")?.log(Logger.Level.WARN, "the kept equalizer profiles do not parse; the equalizer starts flat", e)
        emptyMap()
    }
    features.install<ParametricEqFeature>(
        ParametricEq(settings, scope, outputs, apply, applyCrossfeed, AutoEq(SharedHttp.client {}, fileSystem, dir), stored),
    )
}

internal class ParametricEq(
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
    outputs: Flow<AudioOutput>,
    apply: (EqCurve?) -> Unit,
    applyCrossfeed: (Crossfeed) -> Unit,
    private val autoEq: AutoEq,
    stored: Map<String, EqOutputProfile>,
) : ParametricEqFeature {
    private data class Model(val output: AudioOutput, val perOutput: Boolean, val stored: Map<String, EqOutputProfile>, val bypass: Boolean) {
        val key: String get() = if (perOutput) output.id else EqState.SHARED

        fun state() = EqState(
            output = output,
            perOutput = perOutput,
            profile = stored[key]?.profile ?: EqProfile(),
            known = stored.values.filter { it.output.id != EqState.SHARED },
        )

        /** An output met for the first time starts flat, and is listed from then on. */
        fun met(): Model = if (!perOutput || output.id in stored) this else copy(stored = stored + (output.id to EqOutputProfile(output, FLAT)))
    }

    private val model = MutableStateFlow(Model(UNKNOWN_OUTPUT, settings.flow(AppSettings.eqPerOutput).value, stored, bypass = false))

    override val state: StateFlow<EqState> = model.map { it.state() }.stateIn(scope, SharingStarted.Eagerly, model.value.state())

    override var bypass: Boolean
        get() = model.value.bypass
        set(value) = model.update { it.copy(bypass = value) }

    init {
        scope.launch { outputs.collect { output -> model.update { it.copy(output = output).met() } } }
        scope.launch {
            settings.flow(AppSettings.eqPerOutput).collect { on ->
                model.update { model ->
                    val shared = model.stored[EqState.SHARED]?.profile
                    val first = on && model.output.id !in model.stored && model.output != UNKNOWN_OUTPUT && shared != null
                    model.copy(perOutput = on, stored = if (first) model.stored + (model.output.id to EqOutputProfile(model.output, shared!!)) else model.stored).met()
                }
            }
        }
        scope.launch {
            model.map { it.stored }.distinctUntilChanged().drop(1).collect { settings.put(AppSettings.eqProfiles, encodeProfiles(it.values)) }
        }
        scope.launch {
            model.map { m -> m.state().profile.takeIf { it.parametric && !m.bypass }?.curve }.distinctUntilChanged().collect { apply(it) }
        }
        scope.launch {
            model.map { m -> if (m.bypass) Crossfeed.Off else m.state().profile.crossfeed }.distinctUntilChanged().collect { applyCrossfeed(it) }
        }
    }

    override fun setParametric(on: Boolean) = edit { it.copy(parametric = on) }

    override fun setCurve(curve: EqCurve) = edit { it.copy(curve = curve, edited = it.headphone != null) }

    override fun setBands(bands: List<Float>) = edit { if (it.parametric) it else it.copy(bands = bands) }

    override fun setCrossfeed(level: Crossfeed) = edit { it.copy(crossfeed = level) }

    override fun setPerOutput(on: Boolean) {
        scope.launch { settings.put(AppSettings.eqPerOutput, on) }
    }

    override fun forget(outputId: String) = model.update { it.copy(stored = it.stored - outputId).met() }

    override suspend fun searchHeadphones(query: String): List<HeadphoneMatch> = autoEq.search(query)

    override suspend fun applyHeadphone(match: HeadphoneMatch) {
        val curve = autoEq.curve(match)
        edit { it.copy(parametric = true, curve = curve, headphone = match.name, edited = false) }
    }

    private fun edit(change: (EqProfile) -> EqProfile) = model.update { model ->
        if (model.perOutput && model.output == UNKNOWN_OUTPUT) return@update model
        val entry = model.stored[model.key] ?: EqOutputProfile(if (model.perOutput) model.output else SHARED_OUTPUT, EqProfile())
        model.copy(stored = model.stored + (model.key to entry.copy(profile = change(entry.profile))))
    }

    private companion object {
        val UNKNOWN_OUTPUT = AudioOutput("unknown", "", AudioOutputKind.Other)
        val SHARED_OUTPUT = AudioOutput(EqState.SHARED, "", AudioOutputKind.Other)
        val FLAT = EqProfile(bands = List(10) { 0f })
    }
}
