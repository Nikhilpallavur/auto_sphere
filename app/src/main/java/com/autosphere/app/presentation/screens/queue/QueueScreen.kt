package com.autosphere.app.presentation.screens.queue

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.model.PromptStatus
import com.autosphere.app.presentation.components.EmptyState
import com.autosphere.app.presentation.components.LoadingState
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val scheduleFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM, HH:mm").withZone(ZoneId.systemDefault())

/**
 * The prompt queue.
 *
 * Import uses `OpenDocument` rather than `GetContent` so the returned URI is a
 * real document the app can re-read, and the picker shows the user's actual file
 * tree instead of a media-style chooser.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    onAddPrompt: () -> Unit,
    onEditPrompt: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QueueViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val importLauncher = rememberLauncherForActivityResult(
        // Some file managers report .json as octet-stream, so both are accepted.
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::importFrom) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // No topBar: the shell owns it so the account switcher stays visible.
        floatingActionButton = {
            FloatingActionButton(onClick = onAddPrompt) {
                Icon(Icons.Filled.Add, contentDescription = "Add prompt")
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (state.isImporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Queue-specific actions live in the content rather than the top bar,
            // which is reserved app-wide for the account switcher.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.scopeLabel?.let { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                }
                IconButton(
                    onClick = {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                ) {
                    Icon(Icons.Filled.FileUpload, contentDescription = "Import JSON")
                }
                IconButton(onClick = viewModel::clearQueue) {
                    Icon(Icons.Filled.Delete, contentDescription = "Clear queue")
                }
            }

            StatusFilterRow(
                selected = state.filter,
                onSelect = viewModel::setFilter,
            )

            if (!state.isLoaded) {
                // "Nothing queued" is a claim about the user's data. Don't make
                // it until the query has actually answered.
                LoadingState(message = "Loading your queue…")
            } else if (state.prompts.isEmpty()) {
                EmptyState(
                    title = if (state.filter == null) "Nothing queued" else "Nothing matches",
                    message = if (state.filter == null) {
                        "Import a JSON prompt queue with the upload button, pick a theme, " +
                            "or add a prompt by hand."
                    } else {
                        // Without this the filter looks like an empty queue, and
                        // users clear the queue trying to "fix" it.
                        "No prompts have this status. Clear the filter to see the rest."
                    },
                )
            } else {
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 88.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.prompts, key = { it.id }) { prompt ->
                        PromptRow(
                            prompt = prompt,
                            onClick = { onEditPrompt(prompt.id) },
                            onDelete = { viewModel.delete(prompt.id) },
                            onRetry = { viewModel.retry(prompt.id) },
                            onGenerateNow = { viewModel.generateNow(prompt.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusFilterRow(
    selected: PromptStatus?,
    onSelect: (PromptStatus?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text("All") },
        )
        PromptStatus.entries.forEach { status ->
            FilterChip(
                selected = selected == status,
                onClick = { onSelect(status) },
                label = { Text(status.label()) },
            )
        }
    }
}

@Composable
private fun PromptRow(
    prompt: PromptItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onRetry: () -> Unit,
    onGenerateNow: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                prompt.mediaPrompt,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AssistChip(onClick = onClick, label = { Text(prompt.status.label()) })
                Text(
                    scheduleFormatter.format(prompt.scheduledAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                prompt.themeTag?.let {
                    Text(
                        "#$it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))

                if (prompt.status == PromptStatus.PENDING) {
                    IconButton(onClick = onGenerateNow) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Generate now")
                    }
                }
                if (prompt.status == PromptStatus.FAILED || prompt.status == PromptStatus.SKIPPED) {
                    IconButton(onClick = onRetry) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Retry")
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete")
                }
            }

            prompt.lastError?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal fun PromptStatus.label(): String = when (this) {
    PromptStatus.PENDING -> "Pending"
    PromptStatus.GENERATING -> "Generating"
    PromptStatus.AWAITING_APPROVAL -> "Needs review"
    PromptStatus.PUBLISHING -> "Publishing"
    PromptStatus.PUBLISHED -> "Published"
    PromptStatus.FAILED -> "Failed"
    PromptStatus.SKIPPED -> "Skipped"
}
