package com.autosphere.app.presentation.screens.drafts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autosphere.app.presentation.components.EmptyState
import com.autosphere.app.presentation.components.LoadingState
import com.autosphere.app.presentation.components.MediaImage
import com.autosphere.app.presentation.screens.queue.label

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftsScreen(
    onOpenDraft: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DraftsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // No topBar: the shell owns it so the account switcher stays visible.
    Scaffold(modifier = modifier) { padding ->
        when {
            state.isLoading -> LoadingState(modifier = Modifier.padding(padding))

            state.items.isEmpty() -> EmptyState(
                modifier = Modifier.padding(padding),
                title = "No drafts yet",
                message = "When AutoSphere generates a post that needs your approval, it shows up " +
                    "here — and you get a notification.",
            )

            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.items, key = { it.draft.id }) { item ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDraft(item.draft.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item.draft.mediaUrl?.let { url ->
                                MediaImage(
                                    url = url,
                                    contentDescription = null,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.size(72.dp),
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    item.draft.caption,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                item.prompt?.let {
                                    Text(
                                        it.status.label(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                item { Column(Modifier.height(24.dp)) {} }
            }
        }
    }
}
