package com.autosphere.app.presentation.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autosphere.app.domain.model.AiProviderType
import com.autosphere.app.domain.model.PostingWindow
import com.autosphere.app.presentation.components.ApiKeyField
import com.autosphere.app.presentation.components.DetailRow
import com.autosphere.app.presentation.components.LoadingState
import com.autosphere.app.presentation.components.SectionCard

private val INTERVAL_OPTIONS = listOf(15L, 30L, 60L, 180L, 360L, 720L)
private val DAILY_LIMIT_OPTIONS = listOf(1, 3, 5, 10, 20)
private val GENERATION_HOURS = listOf(0, 6, 8, 12, 18, 22)
private val WINDOW_PRESETS = listOf(
    "9–21" to PostingWindow.ofHours(9, 21),
    "6–23" to PostingWindow.ofHours(6, 23),
    "12–20" to PostingWindow.ofHours(12, 20),
    "22–2" to PostingWindow.ofHours(22, 2),
)

/**
 * Settings, scoped by the top-bar account switcher.
 *
 * The scope banner and the override switch are the first things on screen on
 * purpose: everything below them means something different depending on those
 * two, and a user who misses them will confidently edit the wrong account.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onConnectMeta: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDisconnect by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    if (confirmDisconnect) {
        DisconnectConfirmDialog(
            handle = state.account?.displayHandle ?: "this account",
            onDismiss = { confirmDisconnect = false },
            onConfirm = viewModel::disconnectAccount,
        )
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // No topBar: the shell owns it so the account switcher stays visible.
    ) { padding ->
        if (!state.isLoaded) {
            // The form is bound to `AutomationConfig()` defaults until the real
            // values arrive. Showing it would invite the user to "correct" a
            // value that was never theirs, overwriting what they had saved.
            LoadingState(
                message = "Loading settings…",
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---- Scope + override -------------------------------------------
            SectionCard(
                title = "Editing: ${state.scopeLabel}",
                subtitle = if (state.isGlobalScope) {
                    "These are the defaults every account uses unless it overrides them."
                } else {
                    "Switch accounts from the bar at the top."
                },
            ) {
                if (!state.isGlobalScope) {
                    // The label states what the switch *controls*, and does not
                    // change with its value. It used to read "Use global
                    // automation setup" while switched off, which says the exact
                    // opposite of what was true — the account was on the global
                    // setup precisely because the switch was off.
                    SwitchRow(
                        label = "Use custom setup for this account",
                        checked = state.usesCustomConfig,
                        onCheckedChange = viewModel::setUsesCustomConfig,
                    )
                    Text(
                        text = if (state.usesCustomConfig) {
                            "This account has its own provider, schedule and key."
                        } else {
                            "Following the global setup. The settings below are read-only " +
                                "until you turn this on."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedButton(
                        // Confirmed, not immediate: this deletes the account's
                        // stored token and unlinks its queue items, and it is
                        // adjacent to controls people tap casually.
                        onClick = { confirmDisconnect = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Disconnect this account")
                    }
                } else {
                    Button(onClick = onConnectMeta, modifier = Modifier.fillMaxWidth()) {
                        Text("Connect another account")
                    }
                }
            }

            // ---- AI engine --------------------------------------------------
            SectionCard(
                title = "AI engine",
                subtitle = "Generation is billed to your own provider account, which is what keeps " +
                    "AutoSphere free to run.",
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AiProviderType.entries.forEach { provider ->
                        FilterChip(
                            selected = state.config.provider == provider,
                            onClick = { viewModel.setProvider(provider) },
                            enabled = state.fieldsEditable,
                            label = { Text(provider.displayName) },
                        )
                    }
                }

                if (!state.config.provider.supportsImages) {
                    Text(
                        "${state.config.provider.displayName} generates text only. Instagram needs a " +
                            "hosted image URL, so image posts require OpenAI.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                // Saved keys for this scope, one row per provider. Shown even for
                // providers that are not currently selected, so switching engines
                // makes it obvious which ones are already set up.
                state.savedKeys.forEach { saved ->
                    SavedKeyRow(
                        saved = saved,
                        isActive = saved.alias == state.config.apiKeyAlias,
                        enabled = state.fieldsEditable,
                        onDelete = { viewModel.deleteApiKey(saved.alias) },
                    )
                }

                if (state.showKeyInput) {
                    ApiKeyField(
                        provider = state.config.provider,
                        value = state.apiKeyInput,
                        onValueChange = viewModel::onApiKeyInputChanged,
                        hasSavedKey = state.hasApiKey,
                        enabled = state.fieldsEditable,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = viewModel::saveApiKey,
                            enabled = state.fieldsEditable && !state.isValidatingKey,
                        ) {
                            Text(if (state.isValidatingKey) "Checking…" else "Save & verify")
                        }
                        if (state.isReplacingKey) {
                            TextButton(onClick = viewModel::cancelReplacingKey) { Text("Cancel") }
                        }
                    }
                } else if (state.activeSavedKey != null) {
                    TextButton(
                        onClick = viewModel::startReplacingKey,
                        enabled = state.fieldsEditable,
                    ) {
                        Text("Replace ${state.config.provider.displayName} key")
                    }
                }

                if (state.config.provider == AiProviderType.CUSTOM) {
                    OutlinedTextField(
                        value = state.config.customBaseUrl.orEmpty(),
                        onValueChange = viewModel::setCustomBaseUrl,
                        enabled = state.fieldsEditable,
                        label = { Text("Base URL") },
                        placeholder = { Text("http://192.168.1.10:11434") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Caption model is editable, not a read-only row: providers
                // retire model ids on their own schedule, and a stale default
                // must never be a dead end requiring a rebuild.
                OutlinedTextField(
                    value = state.config.textModel,
                    onValueChange = viewModel::setTextModel,
                    enabled = state.fieldsEditable,
                    label = { Text("Caption model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = viewModel::loadAvailableModels,
                        enabled = state.fieldsEditable && !state.isLoadingModels,
                    ) {
                        Text(
                            if (state.isLoadingModels) {
                                "Loading…"
                            } else {
                                "Show models this key supports"
                            },
                        )
                    }
                }

                if (state.availableModels.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.availableModels.forEach { model ->
                            FilterChip(
                                selected = state.config.textModel == model,
                                onClick = { viewModel.setTextModel(model) },
                                enabled = state.fieldsEditable,
                                label = { Text(model) },
                            )
                        }
                    }
                }

                if (state.config.provider.supportsImages) {
                    DetailRow("Image model", state.config.imageModel)
                }
            }

            // ---- Schedule ---------------------------------------------------
            SectionCard(
                title = "Automation & schedule",
                subtitle = "AutoSphere checks the queue in the background and posts what is due.",
            ) {
                SwitchRow(
                    label = "Post automatically without review",
                    checked = state.config.autoPostEnabled,
                    onCheckedChange = viewModel::setAutoPostEnabled,
                    enabled = state.fieldsEditable,
                )

                Text("Generate content at", style = MaterialTheme.typography.bodyMedium)
                ChipRow(
                    options = GENERATION_HOURS,
                    selected = state.config.generationTimeMinutes / 60,
                    label = { "%02d:00".format(it) },
                    enabled = state.fieldsEditable,
                    onSelect = { viewModel.setGenerationTime(it * 60) },
                )

                Text("Posting window", style = MaterialTheme.typography.bodyMedium)
                ChipRow(
                    options = WINDOW_PRESETS,
                    selected = WINDOW_PRESETS.firstOrNull { it.second == state.config.postingWindow },
                    label = { it.first },
                    enabled = state.fieldsEditable,
                    onSelect = { viewModel.setPostingWindow(it.second) },
                )

                Text("Check every", style = MaterialTheme.typography.bodyMedium)
                ChipRow(
                    options = INTERVAL_OPTIONS,
                    selected = state.config.checkIntervalMinutes,
                    label = { if (it < 60) "${it}m" else "${it / 60}h" },
                    enabled = state.fieldsEditable,
                    onSelect = viewModel::setCheckInterval,
                )

                Text("Daily post limit", style = MaterialTheme.typography.bodyMedium)
                ChipRow(
                    options = DAILY_LIMIT_OPTIONS,
                    selected = state.config.dailyPostLimit,
                    label = { "$it" },
                    enabled = state.fieldsEditable,
                    onSelect = viewModel::setDailyLimit,
                )

                Text(
                    "Android will not run background checks more often than every 15 minutes. " +
                        "Instagram also caps publishing at 50 posts per 24 hours.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedButton(onClick = viewModel::runNow, modifier = Modifier.fillMaxWidth()) {
                    Text("Run a pass now")
                }
            }
        }
    }
}

/**
 * One stored credential: provider, masked value, and a delete button.
 *
 * The value shown is masked in the data layer — the real key never reaches
 * Compose state, so it cannot end up in a screenshot or a crash report.
 */
/** Guard rail for the one action on this screen that destroys data. */
@Composable
private fun DisconnectConfirmDialog(
    handle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Disconnect $handle?") },
        text = {
            Text(
                "Its saved access token is deleted and you'll need to log in with Meta again to " +
                    "reconnect. Queued prompts for this account are kept — they move back to the " +
                    "global pool.",
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) { Text("Disconnect") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun SavedKeyRow(
    saved: SavedApiKey,
    isActive: Boolean,
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isActive) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                },
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Key,
            contentDescription = null,
            tint = if (isActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = saved.provider.displayName + if (isActive) " · in use" else "",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = saved.preview,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        IconButton(onClick = onDelete, enabled = enabled) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "Delete ${saved.provider.displayName} key",
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun <T> ChipRow(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                enabled = enabled,
                label = { Text(label(option)) },
            )
        }
    }
}
