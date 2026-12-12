/*
 * Copyright (C) 2018-2026 Byron 3D Games Studio (www.b3dgs.com) Pierre-Alexandre (contact@b3dgs.com)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.b3dgs.surftracking.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.b3dgs.surftracking.R
import com.b3dgs.surftracking.data.Direction
import com.b3dgs.surftracking.data.Session
import com.b3dgs.surftracking.data.SessionStats
import com.b3dgs.surftracking.data.parseDurationMinutes
import com.b3dgs.surftracking.ui.formatFullDate
import com.b3dgs.surftracking.ui.label
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

private enum class Asking { DATE, START, DURATION, DISCARD, DELETE }

private const val DAY_MILLIS = 86_400_000L
private const val MAX_TYPED = 8
private val START_TIME = Regex("""(\d{1,2})\D+(\d{1,2})""")

/**
 * Form to create a session or to change the stats of one.
 *
 * @param session the session to change, `null` to create one.
 * @param saving a change is being written: nothing else can be asked meanwhile.
 * @param onSave called with the day of the session and its stats.
 * @param onDelete called once the user confirmed that the stats of the session have to go.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionEditorScreen(
    session: Session?,
    saving: Boolean,
    onClose: () -> Unit,
    onSave: (LocalDate, SessionStats) -> Unit,
    onDelete: () -> Unit,
) {
    val original = remember(session?.id) { session?.stats ?: SessionStats() }
    val form = rememberSaveable(session?.id, saver = SessionForm.saver(original)) { SessionForm(original) }
    var day by rememberSaveable { mutableLongStateOf((session?.date ?: LocalDate.now()).toEpochDay()) }
    var asking by rememberSaveable { mutableStateOf<Asking?>(null) }
    val date = LocalDate.ofEpochDay(day)
    val close = { if (form.changed) asking = Asking.DISCARD else onClose() }

    BackHandler(enabled = saving || form.changed) { if (!saving) asking = Asking.DISCARD }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (session == null) R.string.new_session else R.string.edit_session)) },
                navigationIcon = {
                    IconButton(onClick = close, enabled = !saving) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.close))
                    }
                },
                actions = {
                    TextButton(
                        onClick = { onSave(date, form.toStats()) },
                        enabled = !saving && form.valid && (session == null || form.changed),
                    ) {
                        Text(stringResource(R.string.save))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            Spacer(Modifier.height(4.dp))
            if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Fields(session, date, form, enabled = !saving, onAsk = { asking = it })
            }
        }
    }

    when (asking) {
        Asking.DATE -> DateDialog(day, onDismiss = { asking = null }, onConfirm = { day = it })
        Asking.START -> {
            val typed = START_TIME.find(form[SessionField.START])?.groupValues
            TimeDialog(
                title = stringResource(R.string.stat_start),
                hour = typed?.get(1)?.toInt()?.takeIf { it < 24 } ?: LocalTime.now().hour,
                minute = typed?.get(2)?.toInt()?.takeIf { it < 60 } ?: 0,
                onDismiss = { asking = null },
                onConfirm = { hour, minute ->
                    form[SessionField.START] = "%02d:%02d".format(Locale.ROOT, hour, minute)
                },
            )
        }

        Asking.DURATION -> {
            val minutes = parseDurationMinutes(form[SessionField.DURATION]) ?: 60
            TimeDialog(
                title = stringResource(R.string.stat_duration),
                hour = (minutes / 60).coerceAtMost(23),
                minute = minutes % 60,
                onDismiss = { asking = null },
                onConfirm = { hour, minute ->
                    form[SessionField.DURATION] = "%d:%02d".format(Locale.ROOT, hour, minute)
                },
            )
        }

        Asking.DISCARD -> ConfirmDialog(
            title = stringResource(R.string.discard_title),
            text = null,
            confirm = stringResource(R.string.discard),
            dismiss = stringResource(R.string.keep_editing),
            onDismiss = { asking = null },
            onConfirm = onClose,
        )

        Asking.DELETE -> ConfirmDialog(
            title = stringResource(R.string.delete_title),
            text = stringResource(
                if (session?.media.isNullOrEmpty()) R.string.delete_text else R.string.delete_text_media,
            ),
            confirm = stringResource(R.string.delete),
            dismiss = stringResource(R.string.cancel),
            onDismiss = { asking = null },
            onConfirm = onDelete,
        )

        null -> Unit
    }
}

@Composable
private fun Fields(session: Session?, date: LocalDate, form: SessionForm, enabled: Boolean, onAsk: (Asking) -> Unit) {
    val width = Modifier.widthIn(max = 560.dp).fillMaxWidth()
    val row = Arrangement.spacedBy(12.dp)

    if (session == null) {
        PickerField(stringResource(R.string.field_date), formatFullDate(date), enabled, width, Icons.Rounded.Event) {
            onAsk(Asking.DATE)
        }
    } else {
        Column(width) {
            Text(formatFullDate(session.date), style = MaterialTheme.typography.titleMedium)
            if (session.count > 1) {
                Text(
                    stringResource(R.string.session_of, session.index, session.count),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
    Row(width, row) {
        val half = Modifier.weight(1f)
        PickerField(
            label = stringResource(R.string.stat_start),
            value = form[SessionField.START],
            enabled = enabled,
            modifier = half,
            onClear = { form[SessionField.START] = "" },
            onClick = { onAsk(Asking.START) },
        )
        PickerField(
            label = stringResource(R.string.stat_duration),
            value = form[SessionField.DURATION],
            enabled = enabled,
            modifier = half,
            onClear = { form[SessionField.DURATION] = "" },
            onClick = { onAsk(Asking.DURATION) },
        )
    }
    Row(width, row) {
        val half = Modifier.weight(1f)
        NumberField(form, SessionField.SCORE, R.string.stat_score, enabled, half)
        NumberField(form, SessionField.WAVES, R.string.field_waves, enabled, half)
    }

    Section(R.string.summary_waves, width)
    Row(width, row) {
        val half = Modifier.weight(1f)
        NumberField(form, SessionField.WAVE_MIN, R.string.field_wave_min, enabled, half, R.string.unit_meters)
        NumberField(form, SessionField.WAVE_MAX, R.string.field_wave_max, enabled, half, R.string.unit_meters)
    }
    Row(width, row) {
        val half = Modifier.weight(1f)
        NumberField(form, SessionField.PERIOD, R.string.stat_period, enabled, half, R.string.unit_seconds)
        Spacer(half)
    }
    DirectionField(form, SessionField.SWELL, R.string.field_swell, enabled, width)

    Section(R.string.stat_wind, width)
    Row(width, row) {
        val half = Modifier.weight(1f)
        NumberField(form, SessionField.WIND_FORCE, R.string.field_wind_force, enabled, half)
        Spacer(half)
    }
    DirectionField(form, SessionField.WIND, R.string.field_wind, enabled, width)

    Section(R.string.stat_tide, width)
    Row(width, row) {
        val half = Modifier.weight(1f)
        NumberField(form, SessionField.TIDE_START, R.string.field_tide_start, enabled, half, R.string.unit_meters)
        NumberField(form, SessionField.TIDE_END, R.string.field_tide_end, enabled, half, R.string.unit_meters)
    }
    Row(width, row) {
        val half = Modifier.weight(1f)
        NumberField(form, SessionField.COEFFICIENT, R.string.stat_coefficient, enabled, half, last = true)
        Spacer(half)
    }

    if (session?.stats != null) {
        TextButton(
            onClick = { onAsk(Asking.DELETE) },
            modifier = Modifier.padding(top = 12.dp),
            enabled = enabled,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Icon(Icons.Rounded.DeleteOutline, null, Modifier.padding(end = 8.dp))
            Text(stringResource(R.string.delete_session))
        }
    }
}

@Composable
private fun Section(title: Int, modifier: Modifier) {
    Text(
        stringResource(title),
        modifier = modifier.padding(top = 12.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

/** A value chosen in a dialog: looks like a text field, opens the dialog when touched. */
@Composable
private fun PickerField(
    label: String,
    value: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClear: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val click by rememberUpdatedState(onClick)
    LaunchedEffect(interactions) {
        interactions.interactions.collect { if (it is PressInteraction.Release) click() }
    }
    OutlinedTextField(
        value = value,
        onValueChange = {},
        modifier = modifier,
        enabled = enabled,
        readOnly = true,
        label = { Text(label) },
        leadingIcon = icon?.let { { Icon(it, null) } },
        trailingIcon = if (onClear != null && value.isNotEmpty()) {
            {
                IconButton(onClick = onClear, enabled = enabled) {
                    Icon(Icons.Rounded.Clear, stringResource(R.string.clear))
                }
            }
        } else {
            null
        },
        singleLine = true,
        interactionSource = interactions,
    )
}

@Composable
private fun NumberField(
    form: SessionForm,
    field: SessionField,
    label: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    unit: Int? = null,
    last: Boolean = false,
) {
    val decimal = unit != null
    OutlinedTextField(
        value = form[field],
        onValueChange = { typed ->
            form[field] = typed.filter { it.isDigit() || (decimal && it in ".,-") }.take(MAX_TYPED)
        },
        modifier = modifier,
        enabled = enabled,
        label = { Text(stringResource(label)) },
        suffix = unit?.let { { Text(stringResource(it)) } },
        isError = !form.isValid(field),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        singleLine = true,
    )
}

/** Where the swell or the wind comes from: one direction at most, none when the chosen one is touched again. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DirectionField(form: SessionForm, field: SessionField, label: Int, enabled: Boolean, modifier: Modifier) {
    Column(modifier) {
        Text(
            stringResource(label),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Direction.entries.forEach { direction ->
                val selected = form[field] == direction.name
                FilterChip(
                    selected = selected,
                    onClick = { form[field] = if (selected) "" else direction.name },
                    label = { Text(stringResource(direction.label)) },
                    enabled = enabled,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(day: Long, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = day * DAY_MILLIS)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onConfirm(Math.floorDiv(it, DAY_MILLIS)) }
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state)
    }
}

/** Hours and minutes, for a time of the day as well as for a duration. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, hour: Int, minute: Int, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(state) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(state.hour, state.minute)
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String?,
    confirm: String,
    dismiss: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
            ) {
                Text(confirm)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss) } },
    )
}
