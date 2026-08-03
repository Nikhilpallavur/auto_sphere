package com.autosphere.app.presentation.screens.queue

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autosphere.app.domain.model.MediaType
import com.autosphere.app.presentation.components.SectionCard
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val editorFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm").withZone(ZoneId.systemDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptEditorScreen(
    promptId: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PromptEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(promptId) { viewModel.load(promptId) }

    LaunchedEffect(state.isSaved) { if (state.isSaved) onDone() }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeError()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "New prompt" else "Edit prompt") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard(
                title = "Prompt",
                subtitle = "What should the image model draw?",
            ) {
                OutlinedTextField(
                    value = state.mediaPrompt,
                    onValueChange = viewModel::onMediaPromptChanged,
                    label = { Text("Media prompt") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.captionPrompt,
                    onValueChange = viewModel::onCaptionPromptChanged,
                    label = { Text("Caption instruction (optional)") },
                    supportingText = { Text("Leave blank to derive the caption from the prompt.") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.imageUrl,
                    onValueChange = viewModel::onImageUrlChanged,
                    label = { Text("Image URL (optional)") },
                    supportingText = {
                        Text(
                            "Skips image generation and posts this picture instead. Must be a " +
                                "public https:// link — Instagram fetches it itself. Required if " +
                                "your AI provider only writes captions.",
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.hashtagsText,
                    onValueChange = viewModel::onHashtagsChanged,
                    label = { Text("Hashtags") },
                    supportingText = { Text("Space separated. Added verbatim, never rewritten.") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            SectionCard(title = "Post type") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MediaType.entries.forEach { type ->
                        FilterChip(
                            selected = state.mediaType == type,
                            onClick = { viewModel.onMediaTypeChanged(type) },
                            label = { Text(type.label()) },
                        )
                    }
                }
            }

            if (state.availableThemes.isNotEmpty()) {
                SectionCard(
                    title = "Theme",
                    subtitle = "Applies a consistent visual style and caption voice.",
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        FilterChip(
                            selected = state.themeTag == null,
                            onClick = { viewModel.onThemeChanged(null) },
                            label = { Text("None") },
                        )
                        state.availableThemes.forEach { theme ->
                            FilterChip(
                                selected = state.themeTag == theme.id,
                                onClick = { viewModel.onThemeChanged(theme.id) },
                                label = { Text(theme.name) },
                            )
                        }
                    }
                }
            }

            SectionCard(
                title = "Schedule",
                subtitle = editorFormatter.format(state.scheduledAt),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showDatePicker = true }) { Text("Date") }
                    OutlinedButton(onClick = { showTimePicker = true }) { Text("Time") }
                }
            }

            SectionCard(
                title = "Approval",
                subtitle = "Override the global setting for this one item.",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.requiresApproval == null,
                        onClick = { viewModel.onApprovalOverrideChanged(null) },
                        label = { Text("Use default") },
                    )
                    FilterChip(
                        selected = state.requiresApproval == true,
                        onClick = { viewModel.onApprovalOverrideChanged(true) },
                        label = { Text("Review first") },
                    )
                    FilterChip(
                        selected = state.requiresApproval == false,
                        onClick = { viewModel.onApprovalOverrideChanged(false) },
                        label = { Text("Auto-post") },
                    )
                }
            }

            Button(
                onClick = viewModel::save,
                enabled = state.canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Save")
            }
        }
    }

    if (showDatePicker) {
        val zone = ZoneId.systemDefault()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.scheduledAt.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            // The picker returns a UTC midnight; keep the existing
                            // wall-clock time and only replace the date part.
                            val pickedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneId.of("UTC"))
                                .toLocalDate()
                            val currentTime = state.scheduledAt.atZone(zone).toLocalTime()
                            viewModel.onScheduledAtChanged(
                                LocalDateTime.of(pickedDate, currentTime).atZone(zone).toInstant(),
                            )
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTimePicker) {
        val zone = ZoneId.systemDefault()
        val local = state.scheduledAt.atZone(zone)
        val timeState = rememberTimePickerState(
            initialHour = local.hour,
            initialMinute = local.minute,
            is24Hour = true,
        )
        Dialog(onDismissRequest = { showTimePicker = false }) {
            SectionCard(title = "Pick a time") {
                TimePicker(state = timeState)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
                    TextButton(
                        onClick = {
                            val date: LocalDate = local.toLocalDate()
                            viewModel.onScheduledAtChanged(
                                LocalDateTime.of(date.year, date.month, date.dayOfMonth, timeState.hour, timeState.minute)
                                    .atZone(zone)
                                    .toInstant(),
                            )
                            showTimePicker = false
                        },
                    ) { Text("OK") }
                }
            }
        }
    }
}

private fun MediaType.label(): String = when (this) {
    MediaType.TEXT_ONLY -> "Text only"
    MediaType.IMAGE -> "Image"
    MediaType.VIDEO -> "Video"
}
