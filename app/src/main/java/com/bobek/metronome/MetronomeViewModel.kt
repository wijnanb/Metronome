/*
 * This file is part of Metronome.
 * Copyright (C) 2026 Philipp Bobek <philipp.bobek@mailbox.org>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Metronome is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.bobek.metronome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bobek.metronome.data.AppNightMode
import com.bobek.metronome.data.Beats
import com.bobek.metronome.data.Gaps
import com.bobek.metronome.data.Sound
import com.bobek.metronome.data.Subdivisions
import com.bobek.metronome.data.Tempo
import com.bobek.metronome.data.Tick
import com.bobek.metronome.data.TickType
import com.bobek.metronome.settings.SettingsRepository
import kotlin.time.TimeSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAP_WINDOW_MILLIS = 5_000L
private const val MILLIS_PER_MINUTE = 60_000L
private const val SETTINGS_DEBOUNCE_MILLIS = 1_000L

interface IMetronomeViewModel {
    fun getBeatsFlow(): StateFlow<Beats>
    fun setBeats(beats: Beats)
    fun getSubdivisionsFlow(): StateFlow<Subdivisions>
    fun setSubdivisions(subdivisions: Subdivisions)
    fun getGapsFlow(): StateFlow<Gaps>
    fun setGaps(gaps: Gaps)
    fun getTempoFlow(): StateFlow<Tempo>
    fun setTempo(tempo: Tempo)
    fun changeTempo(delta: Int)
    fun changeTempoByStep(step: Int)
    fun tapTempo()
    fun getEmphasizeFirstBeatFlow(): StateFlow<Boolean>
    fun setEmphasizeFirstBeat(emphasizeFirstBeat: Boolean)
    fun getSoundFlow(): StateFlow<Sound>
    fun setSound(sound: Sound)
    fun getNightModeFlow(): StateFlow<AppNightMode>
    fun setNightMode(nightMode: AppNightMode)
    fun getPlayingFlow(): StateFlow<Boolean>
    fun setPlaying(playing: Boolean)
    fun startStop()
    fun getSpeedUpStateFlow(): StateFlow<SpeedUpState>
    fun enableSpeedUp(config: SpeedUpConfig)
    fun handleSpeedUpButtonClick()
    fun getConnectedFlow(): StateFlow<Boolean>
    fun getTickFlow(): SharedFlow<Tick>
    fun setMetronomeService(metronomeService: IMetronomeService?)
}

@OptIn(FlowPreview::class)
@HiltViewModel
class MetronomeViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    timeSource: TimeSource
) : ViewModel(), IMetronomeViewModel {

    private val beatsFlow = MutableStateFlow(Beats())

    private val subdivisionsFlow = MutableStateFlow(Subdivisions())

    private val gapsFlow = MutableStateFlow(Gaps())

    private val tempoFlow = MutableStateFlow(Tempo())

    private val emphasizeFirstBeatFlow = MutableStateFlow(true)

    private val soundFlow = MutableStateFlow(Sound.SQUARE_WAVE)

    private val nightModeFlow = MutableStateFlow(AppNightMode.FOLLOW_SYSTEM)

    private val playingFlow = MutableStateFlow(false)

    private val speedUpStateFlow = MutableStateFlow(SpeedUpState())

    private val connectedFlow = MutableStateFlow(false)

    private val tickFlow = MutableSharedFlow<Tick>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val startMark = timeSource.markNow()

    private val taps = ArrayDeque<Long>()

    private var metronomeService: IMetronomeService? = null

    private var serviceFlowJobs: List<Job> = emptyList()

    private val speedUpController = SpeedUpController(
        stateFlow = speedUpStateFlow,
        getTempo = { tempoFlow.value },
        setTempo = { tempoFlow.value = it },
        setPlaying = { playingFlow.value = it }
    )

    init {
        viewModelScope.launch {
            initFromSettings()
        }

        setupFlowsToMetronomeService()
        setupFlowsToSettings()
        setupSpeedUpController()
    }

    private suspend fun initFromSettings() {
        settingsRepository.getBeats().firstOrNull()?.let { beatsFlow.value = it }
        settingsRepository.getSubdivisions().firstOrNull()?.let { subdivisionsFlow.value = it }
        settingsRepository.getGaps().firstOrNull()?.let { gapsFlow.value = it }
        settingsRepository.getTempo().firstOrNull()?.let { tempoFlow.value = it }
        settingsRepository.getEmphasizeFirstBeat().firstOrNull()?.let { emphasizeFirstBeatFlow.value = it }
        settingsRepository.getSound().firstOrNull()?.let { soundFlow.value = it }
        settingsRepository.getNightMode().firstOrNull()?.let { nightModeFlow.value = it }
    }

    private fun setupFlowsToMetronomeService() {
        viewModelScope.launch {
            beatsFlow.collect { metronomeService?.beats = it }
        }
        viewModelScope.launch {
            subdivisionsFlow.collect { metronomeService?.subdivisions = it }
        }
        viewModelScope.launch {
            gapsFlow.collect { metronomeService?.gaps = it }
        }
        viewModelScope.launch {
            tempoFlow.collect { metronomeService?.tempo = it }
        }
        viewModelScope.launch {
            emphasizeFirstBeatFlow.collect { metronomeService?.emphasizeFirstBeat = it }
        }
        viewModelScope.launch {
            soundFlow.collect { metronomeService?.sound = it }
        }
        viewModelScope.launch {
            playingFlow.collect { metronomeService?.playing = it }
        }
    }

    private fun setupFlowsToSettings() {
        viewModelScope.launch {
            beatsFlow.drop(1).debounce(SETTINGS_DEBOUNCE_MILLIS)
                .collect { settingsRepository.setBeats(it) }
        }
        viewModelScope.launch {
            subdivisionsFlow.drop(1).debounce(SETTINGS_DEBOUNCE_MILLIS)
                .collect { settingsRepository.setSubdivisions(it) }
        }
        viewModelScope.launch {
            gapsFlow.drop(1).debounce(SETTINGS_DEBOUNCE_MILLIS)
                .collect { settingsRepository.setGaps(it) }
        }
        viewModelScope.launch {
            tempoFlow.drop(1).debounce(SETTINGS_DEBOUNCE_MILLIS)
                .collect { settingsRepository.setTempo(it) }
        }
        viewModelScope.launch {
            emphasizeFirstBeatFlow.drop(1).debounce(SETTINGS_DEBOUNCE_MILLIS)
                .collect { settingsRepository.setEmphasizeFirstBeat(it) }
        }
        viewModelScope.launch {
            soundFlow.drop(1).debounce(SETTINGS_DEBOUNCE_MILLIS)
                .collect { settingsRepository.setSound(it) }
        }
        viewModelScope.launch {
            nightModeFlow.drop(1).debounce(SETTINGS_DEBOUNCE_MILLIS)
                .collect { settingsRepository.setNightMode(it) }
        }
    }

    private fun setupSpeedUpController() {
        viewModelScope.launch {
            playingFlow.collect { speedUpController.onPlayingChanged(it) }
        }
        viewModelScope.launch {
            tickFlow.collect { speedUpController.onTick(it) }
        }
    }

    override fun getBeatsFlow(): StateFlow<Beats> = beatsFlow

    override fun setBeats(beats: Beats) {
        this.beatsFlow.value = beats
    }

    override fun getSubdivisionsFlow(): StateFlow<Subdivisions> = subdivisionsFlow

    override fun setSubdivisions(subdivisions: Subdivisions) {
        this.subdivisionsFlow.value = subdivisions
    }

    override fun getGapsFlow(): StateFlow<Gaps> = gapsFlow

    override fun setGaps(gaps: Gaps) {
        this.gapsFlow.value = gaps
    }

    override fun getTempoFlow(): StateFlow<Tempo> = tempoFlow

    override fun setTempo(tempo: Tempo) {
        this.tempoFlow.value = tempo
    }

    override fun changeTempo(delta: Int) {
        updateTempo(tempoFlow.value.value + delta)
    }

    override fun changeTempoByStep(step: Int) {
        require(step != 0) { "step must not be 0" }

        val currentTempoValue = tempoFlow.value.value
        val stepSize = kotlin.math.abs(step)
        val remainder = currentTempoValue % stepSize
        val tempoValue = when {
            step > 0 && remainder == 0 -> currentTempoValue + stepSize
            step > 0 -> currentTempoValue + stepSize - remainder
            remainder == 0 -> currentTempoValue - stepSize
            else -> currentTempoValue - remainder
        }

        updateTempo(tempoValue)
    }

    private fun updateTempo(tempoValue: Int) {
        tempoFlow.value = when {
            tempoValue < Tempo.MIN_VALUE -> Tempo(Tempo.MIN_VALUE)
            tempoValue > Tempo.MAX_VALUE -> Tempo(Tempo.MAX_VALUE)
            else -> Tempo(tempoValue)
        }
    }

    override fun tapTempo() {
        val elapsedMillis = startMark.elapsedNow().inWholeMilliseconds
        pruneOldTaps(elapsedMillis)
        taps.add(elapsedMillis)

        val averageIntervalMillis = averageTapIntervalInMillis() ?: return
        val tempoValue = (MILLIS_PER_MINUTE / averageIntervalMillis).toInt()

        tempoFlow.value = when {
            tempoValue > Tempo.MAX_VALUE -> Tempo(Tempo.MAX_VALUE)
            tempoValue < Tempo.MIN_VALUE -> Tempo(Tempo.MIN_VALUE)
            else -> Tempo(tempoValue)
        }
    }

    private fun pruneOldTaps(elapsedMillis: Long) {
        taps.removeAll { elapsedMillis - it > TAP_WINDOW_MILLIS }
    }

    private fun averageTapIntervalInMillis(): Long? = taps
        .zipWithNext { a, b -> b - a }
        .average()
        .toLong()
        .takeIf { it > 0 }

    override fun getEmphasizeFirstBeatFlow(): StateFlow<Boolean> = emphasizeFirstBeatFlow

    override fun setEmphasizeFirstBeat(emphasizeFirstBeat: Boolean) {
        this.emphasizeFirstBeatFlow.value = emphasizeFirstBeat
    }

    override fun getSoundFlow(): StateFlow<Sound> = soundFlow

    override fun setSound(sound: Sound) {
        this.soundFlow.value = sound
    }

    override fun getNightModeFlow(): StateFlow<AppNightMode> = nightModeFlow

    override fun setNightMode(nightMode: AppNightMode) {
        this.nightModeFlow.value = nightMode
    }

    override fun getPlayingFlow(): StateFlow<Boolean> = playingFlow

    override fun setPlaying(playing: Boolean) {
        this.playingFlow.value = playing
    }

    override fun startStop() {
        this.playingFlow.value = this.playingFlow.value.not()
    }

    override fun getSpeedUpStateFlow(): StateFlow<SpeedUpState> = speedUpStateFlow

    override fun enableSpeedUp(config: SpeedUpConfig) {
        speedUpController.enable(config)
    }

    override fun handleSpeedUpButtonClick() {
        speedUpController.onButtonClick()
    }

    override fun getConnectedFlow(): StateFlow<Boolean> = connectedFlow

    override fun getTickFlow(): SharedFlow<Tick> = tickFlow

    override fun setMetronomeService(metronomeService: IMetronomeService?) {
        this.metronomeService = metronomeService
        connectedFlow.value = metronomeService != null

        serviceFlowJobs.forEach { it.cancel() }
        serviceFlowJobs = emptyList()

        metronomeService?.let {
            setupFlowsFromMetronomeService(metronomeService)

            if (it.playing) {
                updateViewModel(it)
            } else {
                initServiceValues(it)
            }
        }
    }

    private fun setupFlowsFromMetronomeService(metronomeService: IMetronomeService) {
        serviceFlowJobs = listOf(
            viewModelScope.launch {
                metronomeService.getTickFlow().collect { tickFlow.tryEmit(it) }
            },
            viewModelScope.launch {
                metronomeService.getRefreshFlow().collect { updateViewModel(metronomeService) }
            }
        )
    }

    private fun updateViewModel(metronomeService: IMetronomeService) {
        beatsFlow.value = metronomeService.beats
        subdivisionsFlow.value = metronomeService.subdivisions
        gapsFlow.value = metronomeService.gaps
        tempoFlow.value = metronomeService.tempo
        emphasizeFirstBeatFlow.value = metronomeService.emphasizeFirstBeat
        soundFlow.value = metronomeService.sound
        playingFlow.value = metronomeService.playing
    }

    private fun initServiceValues(metronomeService: IMetronomeService) {
        metronomeService.beats = beatsFlow.value
        metronomeService.subdivisions = subdivisionsFlow.value
        metronomeService.gaps = gapsFlow.value
        metronomeService.tempo = tempoFlow.value
        metronomeService.emphasizeFirstBeat = emphasizeFirstBeatFlow.value
        metronomeService.sound = soundFlow.value
        metronomeService.playing = playingFlow.value
    }
}

class ComposeMetronomeViewModel(
    val beats: Beats = Beats(7),
    val subdivisions: Subdivisions = Subdivisions(2),
    val gaps: Gaps = Gaps(sortedSetOf(3, 6)),
    val tempo: Tempo = Tempo(90),
    val emphasizeFirstBeat: Boolean = true,
    val sound: Sound = Sound.SQUARE_WAVE,
    val nightMode: AppNightMode = AppNightMode.FOLLOW_SYSTEM,
    val playing: Boolean = true,
    val connected: Boolean = true
) : IMetronomeViewModel {
    override fun getBeatsFlow(): StateFlow<Beats> = MutableStateFlow(beats)
    override fun setBeats(beats: Beats) = Unit
    override fun getSubdivisionsFlow(): StateFlow<Subdivisions> = MutableStateFlow(subdivisions)
    override fun setSubdivisions(subdivisions: Subdivisions) = Unit
    override fun getGapsFlow(): StateFlow<Gaps> = MutableStateFlow(gaps)
    override fun setGaps(gaps: Gaps) = Unit
    override fun getTempoFlow(): StateFlow<Tempo> = MutableStateFlow(tempo)
    override fun setTempo(tempo: Tempo) = Unit
    override fun changeTempo(delta: Int) = Unit
    override fun changeTempoByStep(step: Int) = Unit
    override fun tapTempo() = Unit
    override fun getEmphasizeFirstBeatFlow(): StateFlow<Boolean> = MutableStateFlow(emphasizeFirstBeat)
    override fun setEmphasizeFirstBeat(emphasizeFirstBeat: Boolean) = Unit
    override fun getSoundFlow(): StateFlow<Sound> = MutableStateFlow(sound)
    override fun setSound(sound: Sound) = Unit
    override fun getNightModeFlow(): StateFlow<AppNightMode> = MutableStateFlow(nightMode)
    override fun setNightMode(nightMode: AppNightMode) = Unit
    override fun getPlayingFlow(): StateFlow<Boolean> = MutableStateFlow(playing)
    override fun setPlaying(playing: Boolean) = Unit
    override fun startStop() = Unit
    override fun getSpeedUpStateFlow(): StateFlow<SpeedUpState> = MutableStateFlow(SpeedUpState())
    override fun enableSpeedUp(config: SpeedUpConfig) = Unit
    override fun handleSpeedUpButtonClick() = Unit
    override fun getConnectedFlow(): StateFlow<Boolean> = MutableStateFlow(connected)
    override fun getTickFlow(): SharedFlow<Tick> = MutableSharedFlow()
    override fun setMetronomeService(metronomeService: IMetronomeService?) = Unit
}

data class SpeedUpConfig(
    val countInBars: Int = 2,
    val barsPerStep: Int = 2,
    val tempoIncrement: Int = 5,
    val finalTempo: Int = 120
)

data class SpeedUpState(
    val enabled: Boolean = false,
    val playing: Boolean = false,
    val phase: SpeedUpPhase = SpeedUpPhase.COUNT_IN,
    val step: Int = 1,
    val bar: Int = 0
) {
    val label: String
        get() = when (phase) {
            SpeedUpPhase.COUNT_IN -> "Count-in"
            SpeedUpPhase.STEP -> "Step $step"
            SpeedUpPhase.FINAL -> "Final"
        }

    val barText: String
        get() = bar.toString()
}

enum class SpeedUpPhase {
    COUNT_IN,
    STEP,
    FINAL
}

private class SpeedUpController(
    private val stateFlow: MutableStateFlow<SpeedUpState>,
    private val getTempo: () -> Tempo,
    private val setTempo: (Tempo) -> Unit,
    private val setPlaying: (Boolean) -> Unit
) {
    private var config: SpeedUpConfig = SpeedUpConfig()
    private var startTempo: Tempo? = null
    private var previousPlaying = false

    fun enable(config: SpeedUpConfig) {
        this.config = config.coerce()
        startTempo = null
        previousPlaying = false
        stateFlow.value = SpeedUpState(enabled = true)
    }

    fun onButtonClick() {
        val state = stateFlow.value
        if (!state.enabled) return

        if (state.playing) {
            setPlaying(false)
        } else {
            startTempo = null
            previousPlaying = false
            stateFlow.value = SpeedUpState()
        }
    }

    fun onPlayingChanged(playing: Boolean) {
        val state = stateFlow.value
        if (!state.enabled) {
            previousPlaying = playing
            return
        }

        if (playing && !previousPlaying) {
            startTempo = getTempo()
            stateFlow.value = SpeedUpState(enabled = true, playing = true)
        }

        if (!playing && previousPlaying) {
            startTempo?.let(setTempo)
            stateFlow.value = SpeedUpState(enabled = true)
        }

        previousPlaying = playing
    }

    fun onTick(tick: Tick) {
        val state = stateFlow.value
        if (!state.enabled || !state.playing || tick.beat != 1 || tick.type == TickType.SUB) return

        val shouldIncreaseTempo = state.shouldIncreaseTempo(config)
        val nextState = state.next(config)

        stateFlow.value = if (shouldIncreaseTempo && getTempo().value < config.finalTempo) {
            val nextTempo = (getTempo().value + config.tempoIncrement).coerceAtMost(config.finalTempo)
            setTempo(Tempo(nextTempo))
            if (nextTempo >= config.finalTempo) {
                nextState.copy(phase = SpeedUpPhase.FINAL)
            } else {
                nextState
            }
        } else if (getTempo().value >= config.finalTempo && nextState.phase == SpeedUpPhase.STEP) {
            nextState.copy(phase = SpeedUpPhase.FINAL)
        } else {
            nextState
        }
    }

    private fun SpeedUpConfig.coerce(): SpeedUpConfig = SpeedUpConfig(
        countInBars = countInBars.coerceAtLeast(0),
        barsPerStep = barsPerStep.coerceAtLeast(1),
        tempoIncrement = tempoIncrement.coerceAtLeast(1),
        finalTempo = finalTempo.coerceIn(Tempo.MIN_VALUE, Tempo.MAX_VALUE)
    )

    private fun SpeedUpState.next(config: SpeedUpConfig): SpeedUpState = when (phase) {
        SpeedUpPhase.COUNT_IN -> {
            val nextBar = bar + 1
            if (nextBar > config.countInBars) {
                copy(phase = SpeedUpPhase.STEP, step = 1, bar = 1)
            } else {
                copy(bar = nextBar)
            }
        }

        SpeedUpPhase.STEP -> {
            val nextBar = bar + 1
            if (nextBar > config.barsPerStep) {
                copy(step = step + 1, bar = 1)
            } else {
                copy(bar = nextBar)
            }
        }

        SpeedUpPhase.FINAL -> copy(bar = bar + 1)
    }

    private fun SpeedUpState.shouldIncreaseTempo(config: SpeedUpConfig): Boolean =
        phase == SpeedUpPhase.STEP && bar >= config.barsPerStep
}
