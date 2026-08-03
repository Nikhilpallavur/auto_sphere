package com.autosphere.app.presentation.screens.drafts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autosphere.app.presentation.components.LoadingState
import com.autosphere.app.presentation.components.MediaImage
import com.autosphere.app.presentation.components.SectionCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftDetailScreen(
    draftId: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DraftDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(draftId) { viewModel.load(draftId) }
    LaunchedEffect(state.isDone) { if (state.isDone) onDone() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Review draft") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(padding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.busyMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }

            state.draft?.mediaUrl?.let { url ->
                MediaImage(
                    url = url,
                    contentDescription = "Generated image",
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        // Reserves the square before the bitmap lands, so the
                        // controls below it never jump once loading finishes.
                        .aspectRatio(1f),
                )
            }

            if (state.mediaExpired) {
                SectionCard(
                    title = "Image link expired",
                    subtitle = "The AI provider only hosts generated images for about an hour, " +
                        "and Instagram fetches the image itself. Regenerate before publishing.",
                ) {
                    Button(
                        onClick = viewModel::regenerate,
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Regenerate")
                    }
                }
            }

            SectionCard(title = "Caption") {
                OutlinedTextField(
                    value = state.caption,
                    onValueChange = viewModel::onCaptionChanged,
                    minLines = 5,
                    supportingText = { Text("${state.caption.length} / 2200") },
                    isError = state.caption.length > 2200,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = viewModel::saveCaption, enabled = !state.isBusy) {
                        Text("Save caption")
                    }
                    TextButton(onClick = viewModel::regenerate, enabled = !state.isBusy) {
                        Text("Regenerate")
                    }
                }
            }

            state.prompt?.let { prompt ->
                SectionCard(title = "From prompt") {
                    Text(prompt.mediaPrompt, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Button(
                onClick = viewModel::publishNow,
                enabled = !state.isBusy &&
                    !state.mediaExpired &&
                    state.caption.isNotBlank() &&
                    state.canReachNetwork,
                modifier = Modifier.fillMaxWidth(),
            ) {
                // The label carries the reason. A button that is simply greyed
                // out with no explanation is the thing users report as a bug.
                Text(
                    if (state.canReachNetwork) {
                        "Approve & post now"
                    } else {
                        "Offline — can't post right now"
                    },
                )
            }

            OutlinedButton(
                onClick = viewModel::discard,
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Discard")
            }
        }
    }
}
