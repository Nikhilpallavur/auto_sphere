package com.autosphere.app.presentation.screens.themes

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autosphere.app.presentation.components.SectionCard

private val COUNT_OPTIONS = listOf(5, 10, 20, 30, 50)
private val SPACING_OPTIONS = listOf(6L, 12L, 24L, 48L)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeCatalogScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ThemeCatalogViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    // Prompts added: the user's task here is complete, so return them to where
    // they can see the result rather than leaving them on the catalogue.
    LaunchedEffect(state.isDone) {
        if (state.isDone) onDone()
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Themes") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isSeeding) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Text(
                "A theme fixes the visual style and caption voice, then seeds the queue with " +
                    "starter prompts you can edit like any other item.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            state.themes.forEach { theme ->
                val selected = state.selectedThemeId == theme.id
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.select(theme.id) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        },
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(theme.name, style = MaterialTheme.typography.titleMedium)
                        Text(theme.description, style = MaterialTheme.typography.bodyMedium)
                        if (selected) {
                            Text(
                                "Style: ${theme.styleSuffix}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (state.selectedThemeId != null) {
                SectionCard(title = "Add to queue") {
                    Text("How many posts", style = MaterialTheme.typography.bodyMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        COUNT_OPTIONS.forEach { count ->
                            FilterChip(
                                selected = state.postCount == count,
                                onClick = { viewModel.setPostCount(count) },
                                label = { Text("$count") },
                            )
                        }
                    }

                    Text("Spacing", style = MaterialTheme.typography.bodyMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SPACING_OPTIONS.forEach { hours ->
                            FilterChip(
                                selected = state.spacingHours == hours,
                                onClick = { viewModel.setSpacingHours(hours) },
                                label = { Text(if (hours < 24) "${hours}h" else "${hours / 24}d") },
                            )
                        }
                    }

                    Button(
                        onClick = viewModel::addToQueue,
                        enabled = !state.isSeeding,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Add ${state.postCount} prompts")
                    }
                }
            }
        }
    }
}
