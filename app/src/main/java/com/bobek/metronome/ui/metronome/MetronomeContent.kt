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

package com.bobek.metronome.ui.metronome

import android.content.res.Configuration
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bobek.metronome.IMetronomeViewModel
import com.bobek.metronome.ComposeMetronomeViewModel
import com.bobek.metronome.R
import com.bobek.metronome.SpeedUpConfig
import com.bobek.metronome.SpeedUpState
import com.bobek.metronome.data.Beats
import com.bobek.metronome.data.Subdivisions
import com.bobek.metronome.data.Tempo
import com.bobek.metronome.ui.TestConstants
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.ceil

@Composable
@PreviewScreenSizes
@OptIn(ExperimentalMaterial3Api::class)
fun MetronomeContent(viewModel: IMetronomeViewModel = ComposeMetronomeViewModel(connected = true)) {
    var showSpeedUpSheet by rememberSaveable { mutableStateOf(false) }
    var speedUpInput by rememberSaveable(stateSaver = SpeedUpInput.Saver) {
        mutableStateOf(SpeedUpInput())
    }
    val speedUpState by viewModel.getSpeedUpStateFlow().collectAsState()
    val onSpeedUpClick = {
        if (speedUpState.enabled) {
            viewModel.handleSpeedUpButtonClick()
        } else {
            showSpeedUpSheet = true
        }
    }

    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        LandscapeContent(
            viewModel = viewModel,
            speedUpState = speedUpState,
            onSpeedUpClick = onSpeedUpClick
        )
    } else {
        PortraitContent(
            viewModel = viewModel,
            speedUpState = speedUpState,
            onSpeedUpClick = onSpeedUpClick
        )
    }

    if (showSpeedUpSheet) {
        SpeedUpBottomSheet(
            input = speedUpInput,
            onInputChange = { speedUpInput = it },
            onApply = {
                viewModel.enableSpeedUp(speedUpInput.toConfig())
                showSpeedUpSheet = false
            },
            onDismiss = { showSpeedUpSheet = false }
        )
    }

}

@Composable
private fun LandscapeContent(
    viewModel: IMetronomeViewModel,
    speedUpState: SpeedUpState,
    onSpeedUpClick: () -> Unit
) {
    var fiveStepTempoChange by rememberSaveable { mutableStateOf(false) }

    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(2f)
                .fillMaxSize()
                .padding(dimensionResource(R.dimen.root_layout_padding)),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            BeatsControlSection(viewModel)

            SubdivisionsControlSection(viewModel)

            TempoControlSection(viewModel)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .padding(dimensionResource(R.dimen.root_layout_padding)),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            TickVisualizationArea(
                viewModel = viewModel,
                modifier = Modifier.padding(bottom = dimensionResource(R.dimen.general_spacing)),
                rows = 2
            )

            Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.general_spacing))) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.general_spacing)),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        DecrementTempoButton(
                            viewModel = viewModel,
                            fiveStepTempoChange = fiveStepTempoChange,
                            modifier = Modifier.metronomeButtonSize(),
                            iconSize = dimensionResource(R.dimen.button_icon_size)
                        )
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        IncrementTempoButton(
                            viewModel = viewModel,
                            fiveStepTempoChange = fiveStepTempoChange,
                            modifier = Modifier.metronomeButtonSize(),
                            iconSize = dimensionResource(R.dimen.button_icon_size)
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.general_spacing)),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        TapTempoButton(
                            viewModel = viewModel,
                            modifier = Modifier.metronomeButtonSize(),
                            iconSize = dimensionResource(R.dimen.button_icon_size)
                        )
                        TempoStepToggleButton(
                            fiveStepTempoChange = fiveStepTempoChange,
                            onFiveStepTempoChange = { fiveStepTempoChange = it },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .metronomeHalfButtonSize()
                        )
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        StartStopButton(
                            viewModel = viewModel,
                            modifier = Modifier.metronomeButtonSize(),
                            iconSize = dimensionResource(R.dimen.button_icon_size)
                        )
                        SpeedUpButton(
                            state = speedUpState,
                            onClick = onSpeedUpClick,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .then(
                                    if (speedUpState.enabled && speedUpState.playing) {
                                        Modifier.metronomeFullButtonSize()
                                    } else {
                                        Modifier.metronomeHalfButtonSize()
                                    }
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PortraitContent(
    viewModel: IMetronomeViewModel,
    speedUpState: SpeedUpState,
    onSpeedUpClick: () -> Unit
) {
    var fiveStepTempoChange by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(dimensionResource(R.dimen.root_layout_padding)),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        TickVisualizationArea(
            viewModel = viewModel,
            modifier = Modifier.padding(bottom = dimensionResource(R.dimen.general_spacing)),
            rows = 1
        )

        BeatsControlSection(viewModel)

        SubdivisionsControlSection(viewModel)

        TempoControlSection(viewModel)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = dimensionResource(R.dimen.general_spacing)),
            horizontalArrangement = Arrangement.spacedBy(
                dimensionResource(R.dimen.general_spacing),
                Alignment.CenterHorizontally
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                DecrementTempoButton(
                    viewModel = viewModel,
                    fiveStepTempoChange = fiveStepTempoChange,
                    modifier = Modifier.metronomeButtonSize(),
                    iconSize = dimensionResource(R.dimen.button_icon_size)
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                TapTempoButton(
                    viewModel = viewModel,
                    modifier = Modifier.metronomeButtonSize(),
                    iconSize = dimensionResource(R.dimen.button_icon_size)
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                IncrementTempoButton(
                    viewModel = viewModel,
                    fiveStepTempoChange = fiveStepTempoChange,
                    modifier = Modifier.metronomeButtonSize(),
                    iconSize = dimensionResource(R.dimen.button_icon_size)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(dimensionResource(R.dimen.button_height))
                .padding(top = dimensionResource(R.dimen.general_spacing)),
            horizontalArrangement = Arrangement.spacedBy(
                dimensionResource(R.dimen.general_spacing),
                Alignment.CenterHorizontally
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                TempoStepToggleButton(
                    fiveStepTempoChange = fiveStepTempoChange,
                    onFiveStepTempoChange = { fiveStepTempoChange = it },
                    modifier = Modifier.metronomeHalfButtonSize()
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                StartStopButton(
                    viewModel = viewModel,
                    modifier = Modifier.metronomeButtonSize(),
                    iconSize = dimensionResource(R.dimen.button_icon_size)
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                SpeedUpButton(
                    state = speedUpState,
                    onClick = onSpeedUpClick,
                    modifier = if (speedUpState.enabled && speedUpState.playing) {
                        Modifier.metronomeFullButtonSize()
                    } else {
                        Modifier.metronomeHalfButtonSize()
                    }
                )
            }
        }
    }
}

@Composable
private fun TickVisualizationArea(
    viewModel: IMetronomeViewModel,
    modifier: Modifier,
    rows: Int = 1
) {
    val maxItemsInEachRow = ceil(Beats.MAX_VALUE.toFloat() / rows).toInt()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.general_spacing))
    ) {
        for (rowIndex in 0 until rows) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(dimensionResource(R.dimen.tick_visualization_size)),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (position in 1..maxItemsInEachRow) {
                    TickVisualization(
                        state = TickVisualizationState(
                            viewModel = viewModel,
                            beatsValue = position + rowIndex * maxItemsInEachRow
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun BeatsControlSection(viewModel: IMetronomeViewModel) {
    val beats by viewModel.getBeatsFlow().collectAsState()

    ControlSection(
        label = stringResource(R.string.beats_label),
        value = beats.value,
        onValueChange = { viewModel.setBeats(Beats(it)) },
        valueRange = Beats.valueRange,
        sliderTestTag = TestConstants.BEATS_SLIDER,
        editTestTag = TestConstants.BEATS_EDIT
    )
}

@Composable
private fun SubdivisionsControlSection(viewModel: IMetronomeViewModel) {
    val subdivisions by viewModel.getSubdivisionsFlow().collectAsState()

    ControlSection(
        label = stringResource(R.string.subdivisions_label),
        value = subdivisions.value,
        onValueChange = { viewModel.setSubdivisions(Subdivisions(it)) },
        valueRange = Subdivisions.valueRange,
        sliderTestTag = TestConstants.SUBDIVISIONS_SLIDER,
        editTestTag = TestConstants.SUBDIVISIONS_EDIT
    )
}

@Composable
private fun TempoControlSection(viewModel: IMetronomeViewModel) {
    val tempo by viewModel.getTempoFlow().collectAsState()

    ControlSection(
        label = stringResource(R.string.tempo_label),
        marking = stringResource(tempo.marking.labelResourceId),
        value = tempo.value,
        onValueChange = { viewModel.setTempo(Tempo(it)) },
        valueRange = Tempo.valueRange,
        sliderTestTag = TestConstants.TEMPO_SLIDER,
        editTestTag = TestConstants.TEMPO_EDIT,
        markingTestTag = TestConstants.TEMPO_MARKING_TEXT
    )
}

@Composable
private fun ControlSection(
    label: String = "",
    marking: String = "",
    value: Int = 0,
    onValueChange: (Int) -> Unit,
    valueRange: IntRange = IntRange.EMPTY,
    sliderTestTag: String = "",
    editTestTag: String = "",
    markingTestTag: String = ""
) {
    var text by rememberSaveable { mutableStateOf(value.toString()) }

    var previousValue by rememberSaveable { mutableIntStateOf(value) }
    if (value != previousValue) {
        text = value.toString()
        @Suppress("AssignedValueIsNeverRead")
        previousValue = value
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                Text(marking, style = MaterialTheme.typography.labelLarge, modifier = Modifier.testTag(markingTestTag))
            }
            Slider(
                value = value.toFloat(),
                onValueChange = { onValueChange(it.toInt()) },
                valueRange = valueRange.first.toFloat()..valueRange.last.toFloat(),
                steps = valueRange.last - valueRange.first - 1,
                modifier = Modifier.testTag(sliderTestTag)
            )
        }
        OutlinedTextField(
            value = text,
            onValueChange = { value ->
                text = value
                    .dropWhile { it == '0' }
                    .take(3)
                if (isValidNumber(text, valueRange)) {
                    onValueChange(text.toInt())
                }
            },
            modifier = Modifier
                .width(72.dp)
                .padding(start = dimensionResource(R.dimen.general_spacing))
                .testTag(editTestTag),
            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            isError = !isValidNumber(text, valueRange)
        )
    }
}

private fun isValidNumber(text: String, range: IntRange): Boolean =
    text.toIntOrNull()
        ?.let { it in range }
        ?: false

@Composable
private fun StartStopButton(
    viewModel: IMetronomeViewModel,
    modifier: Modifier = Modifier,
    iconSize: Dp = Dp.Unspecified
) {
    val playing by viewModel.getPlayingFlow().collectAsState()

    FilledIconButton(
        onClick = { viewModel.startStop() },
        modifier = modifier,
        shape = metronomeButtonShape()
    ) {
        Icon(
            imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = stringResource(R.string.start_stop_button_description),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun TapTempoButton(
    viewModel: IMetronomeViewModel,
    modifier: Modifier = Modifier,
    iconSize: Dp = Dp.Unspecified
) {
    val hapticFeedback = LocalHapticFeedback.current

    FilledTonalIconButton(
        onClick = {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
            viewModel.tapTempo()
        },
        modifier = modifier,
        shape = metronomeButtonShape()
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_drum),
            contentDescription = stringResource(R.string.tap_tempo_button_description),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun SpeedUpButton(
    state: SpeedUpState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.enabled) {
        FilledIconButton(
            onClick = onClick,
            modifier = modifier,
            shape = metronomeButtonShape(),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
        ) {
            if (state.playing) {
                SpeedUpButtonProgress(state)
            } else {
                SpeedUpButtonIcon()
            }
        }
    } else {
        FilledTonalIconButton(
            onClick = onClick,
            modifier = modifier,
            shape = metronomeButtonShape()
        ) {
            SpeedUpButtonIcon()
        }
    }
}

@Composable
private fun SpeedUpButtonProgress(state: SpeedUpState) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = state.label,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge
        )
        Text(
            text = state.barText,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun SpeedUpButtonIcon() {
    Icon(
        imageVector = Icons.Filled.Speed,
        contentDescription = "Speed up",
        modifier = Modifier.size(dimensionResource(R.dimen.button_icon_size) / 1.5f)
    )
}

@Composable
private fun IncrementTempoButton(
    viewModel: IMetronomeViewModel,
    fiveStepTempoChange: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = Dp.Unspecified
) {
    TempoActionButton(
        modifier = modifier,
        label = if (fiveStepTempoChange) "+5" else "+",
        iconSize = iconSize,
        contentDescription = stringResource(R.string.increment_tempo_button_description),
        onClick = {
            if (fiveStepTempoChange) viewModel.changeTempoByStep(5) else viewModel.changeTempo(1)
        },
        onLongClick = { viewModel.changeTempo(10) }
    )
}

@Composable
private fun DecrementTempoButton(
    viewModel: IMetronomeViewModel,
    fiveStepTempoChange: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = Dp.Unspecified
) {
    TempoActionButton(
        modifier = modifier,
        label = if (fiveStepTempoChange) "-5" else "-",
        iconSize = iconSize,
        contentDescription = stringResource(R.string.decrement_tempo_button_description),
        onClick = {
            if (fiveStepTempoChange) viewModel.changeTempoByStep(-5) else viewModel.changeTempo(-1)
        },
        onLongClick = { viewModel.changeTempo(-10) }
    )
}

@Composable
private fun TempoActionButton(
    label: String,
    iconSize: Dp,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val viewConfiguration = LocalViewConfiguration.current
    val hapticFeedback = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)

    LaunchedEffect(interactionSource, viewConfiguration, hapticFeedback) {
        var isLongClick = false

        interactionSource.interactions.collectLatest { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    isLongClick = false
                    delay(viewConfiguration.longPressTimeoutMillis)
                    isLongClick = true
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnLongClick()
                }

                is PressInteraction.Release -> {
                    if (isLongClick.not()) {
                        currentOnClick()
                    }
                }

                is PressInteraction.Cancel -> {
                    isLongClick = true
                }
            }
        }
    }

    FilledTonalIconButton(
        onClick = {},
        modifier = modifier,
        shape = metronomeButtonShape(),
        interactionSource = interactionSource
    ) {
        Box(
            modifier = Modifier
                .size(iconSize)
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineSmall
            )
        }
    }
}

@Composable
private fun TempoStepToggleButton(
    fiveStepTempoChange: Boolean,
    onFiveStepTempoChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (fiveStepTempoChange) {
        FilledIconButton(
            onClick = { onFiveStepTempoChange(false) },
            modifier = modifier,
            shape = metronomeButtonShape(),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
        ) {
            TempoStepToggleButtonLabel()
        }
    } else {
        FilledTonalIconButton(
            onClick = { onFiveStepTempoChange(true) },
            modifier = modifier,
            shape = metronomeButtonShape()
        ) {
            TempoStepToggleButtonLabel()
        }
    }
}

@Composable
private fun TempoStepToggleButtonLabel() {
    Text(
        text = "±5",
        style = MaterialTheme.typography.titleMedium
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedUpBottomSheet(
    input: SpeedUpInput,
    onInputChange: (SpeedUpInput) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Start with a count-in, repeat each tempo for a number of bars, then increase until the maximum tempo is reached.",
                style = MaterialTheme.typography.bodyLarge
            )

            SpeedUpNumberField(
                value = input.countInBars,
                onValueChange = { onInputChange(input.copy(countInBars = it)) },
                label = "Count-in bars",
                placeholder = "Bars before first step"
            )

            SpeedUpNumberField(
                value = input.barsPerStep,
                onValueChange = { onInputChange(input.copy(barsPerStep = it)) },
                label = "Step length (bars)",
                placeholder = "Number of bars in each step"
            )

            SpeedUpNumberField(
                value = input.tempoIncrement,
                onValueChange = { onInputChange(input.copy(tempoIncrement = it)) },
                label = "Tempo increment",
                placeholder = "Tempo increase per step"
            )

            SpeedUpNumberField(
                value = input.maximumBpm,
                onValueChange = { onInputChange(input.copy(maximumBpm = it)) },
                label = "Final tempo",
                placeholder = "Target tempo to reach"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Button(onClick = onApply) {
                    Text("Apply")
                }
            }
        }
    }
}

@Composable
private fun SpeedUpNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true
    )
}

private data class SpeedUpInput(
    val countInBars: String = "2",
    val barsPerStep: String = "2",
    val tempoIncrement: String = "5",
    val maximumBpm: String = "120"
) {
    companion object {
        val Saver = listSaver<SpeedUpInput, String>(
            save = {
                listOf(
                    it.countInBars,
                    it.barsPerStep,
                    it.tempoIncrement,
                    it.maximumBpm
                )
            },
            restore = {
                SpeedUpInput(
                    countInBars = it[0],
                    barsPerStep = it[1],
                    tempoIncrement = it[2],
                    maximumBpm = it[3]
                )
            }
        )
    }
}

private fun SpeedUpInput.toConfig(): SpeedUpConfig = SpeedUpConfig(
    countInBars = countInBars.toIntOrNull() ?: SpeedUpConfig().countInBars,
    barsPerStep = barsPerStep.toIntOrNull() ?: SpeedUpConfig().barsPerStep,
    tempoIncrement = tempoIncrement.toIntOrNull() ?: SpeedUpConfig().tempoIncrement,
    finalTempo = maximumBpm.toIntOrNull() ?: SpeedUpConfig().finalTempo
)

@Composable
private fun metronomeButtonShape(): RoundedCornerShape =
    RoundedCornerShape(dimensionResource(R.dimen.button_corner_shape))

@Composable
private fun Modifier.metronomeButtonSize(): Modifier = this
    .widthIn(Dp.Unspecified, dimensionResource(R.dimen.button_width))
    .heightIn(Dp.Unspecified, dimensionResource(R.dimen.button_height))
    .fillMaxSize()

@Composable
private fun Modifier.metronomeHalfButtonSize(): Modifier = this
    .size(
        width = dimensionResource(R.dimen.button_width) / 2,
        height = dimensionResource(R.dimen.button_height) / 2
    )

@Composable
private fun Modifier.metronomeFullButtonSize(): Modifier = this
    .size(
        width = dimensionResource(R.dimen.button_width),
        height = dimensionResource(R.dimen.button_height)
    )
