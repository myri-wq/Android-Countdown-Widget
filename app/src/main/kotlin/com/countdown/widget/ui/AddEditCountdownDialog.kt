package com.countdown.widget.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.countdown.widget.R
import com.countdown.widget.domain.CardTheme
import com.countdown.widget.domain.TitleValidation
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Create/edit dialog for a countdown.
 *
 * Delete is offered only in edit mode. Validation errors arrive through
 * [EditorUiState.titleError] rather than being recomputed here, so the dialog and
 * the repository cannot disagree about what is valid.
 */
@Composable
fun AddEditCountdownDialog(
    state: EditorUiState,
    onTitleChange: (String) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onThemeChange: (CardTheme) -> Unit,
    onBackgroundImagePicked: (String) -> Unit,
    onBackgroundImageCleared: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var isDatePickerOpen by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (state.isEditing) R.string.editor_title_edit else R.string.editor_title_create,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                TitleField(
                    title = state.title,
                    error = state.titleError,
                    length = state.titleLength,
                    maxLength = state.maxTitleLength,
                    onTitleChange = onTitleChange,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.editor_field_date),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    OutlinedButton(
                        onClick = { isDatePickerOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(CountdownFormatter.formatDate(state.targetDate))
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.editor_field_theme),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    ThemePicker(selected = state.theme, onThemeSelected = onThemeChange)
                }

                BackgroundImageField(
                    hasImage = state.hasBackgroundImage,
                    onPick = onBackgroundImagePicked,
                    onClear = onBackgroundImageCleared,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSave) {
                Text(stringResource(R.string.editor_action_save))
            }
        },
        dismissButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.canDelete) {
                    TextButton(onClick = onDelete) {
                        Text(
                            text = stringResource(R.string.editor_action_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.editor_action_cancel))
                }
            }
        },
    )

    if (isDatePickerOpen) {
        TargetDatePickerDialog(
            initialDate = state.targetDate,
            onDateSelected = {
                onDateChange(it)
                isDatePickerOpen = false
            },
            onDismiss = { isDatePickerOpen = false },
        )
    }
}

/**
 * Gallery background entry: pick, replace, or clear.
 *
 * Uses [ActivityResultContracts.PickVisualMedia], which routes to the system photo
 * picker. That deliberately grants access to one chosen image rather than the whole
 * library, so this needs no storage permission and no runtime permission prompt.
 */
@Composable
private fun BackgroundImageField(
    hasImage: Boolean,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
) {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        // Null means the user backed out of the picker; leave the state alone.
        uri?.let { onPick(it.toString()) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.editor_field_background),
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            text = stringResource(
                if (hasImage) {
                    R.string.editor_background_selected
                } else {
                    R.string.editor_background_none
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = {
                    launcher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    stringResource(
                        if (hasImage) {
                            R.string.editor_action_change_background
                        } else {
                            R.string.editor_action_pick_background
                        },
                    ),
                )
            }
            if (hasImage) {
                TextButton(onClick = onClear) {
                    Text(
                        text = stringResource(R.string.editor_action_clear_background),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun TitleField(
    title: String,
    error: TitleValidation?,
    length: Int,
    maxLength: Int,
    onTitleChange: (String) -> Unit,
) {
    val errorMessage = when (error) {
        TitleValidation.Blank -> stringResource(R.string.editor_error_title_blank)
        is TitleValidation.TooLong -> stringResource(R.string.editor_error_title_too_long, maxLength)
        // Valid or absent: nothing to show.
        else -> null
    }

    OutlinedTextField(
        value = title,
        onValueChange = { candidate ->
            // Hard-stop at the cap so the field cannot hold an unsavable value.
            if (candidate.length <= maxLength) onTitleChange(candidate)
        },
        label = { Text(stringResource(R.string.editor_field_title)) },
        singleLine = true,
        isError = errorMessage != null,
        supportingText = {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = errorMessage.orEmpty(),
                    modifier = Modifier.weight(1f),
                    color = if (errorMessage != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    text = stringResource(R.string.editor_title_counter, length, maxLength),
                    textAlign = TextAlign.End,
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TargetDatePickerDialog(
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    // The picker works in UTC millis; converting through UTC both ways keeps the
    // calendar date the user tapped from shifting by a day.
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli(),
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onDateSelected(
                            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate(),
                        )
                    }
                },
            ) {
                Text(stringResource(R.string.editor_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.editor_action_cancel))
            }
        },
    ) {
        DatePicker(state = pickerState)
    }
}
