package com.autosphere.app.presentation.screens.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autosphere.app.domain.model.PostOutcome
import com.autosphere.app.presentation.components.AccentStatTile
import com.autosphere.app.presentation.components.BentoCard
import com.autosphere.app.presentation.components.DetailRow
import com.autosphere.app.presentation.components.GradientButton
import com.autosphere.app.presentation.components.LoadingState
import com.autosphere.app.presentation.components.StatusPill
import com.autosphere.app.presentation.theme.Accents
import com.autosphere.app.presentation.theme.AutoSphereBackground
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dashboardFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM, HH:mm").withZone(ZoneId.systemDefault())

/**
 * Home screen: connection health, queue at a glance, recent activity.
 *
 * Laid out as a bento grid of accented tiles rather than a list of rows so the
 * four numbers that matter are legible in one glance. Each accent is bound to a
 * meaning in `Accents` and reused wherever that state appears.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onConnectMeta: () -> Unit,
    onBrowseThemes: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val runMessage by viewModel.runMessage.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Reports what a manual pass actually did. Without this a run that
    // legitimately did nothing — outside the window, nothing due, cap reached —
    // is indistinguishable from a broken button.
    LaunchedEffect(runMessage) {
        runMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeRunMessage()
        }
    }

    // No topBar: the shell owns it so the account switcher stays visible.
    Scaffold(
        modifier = modifier,
        // Transparent so `AutoSphereBackground`'s OLED base and ambient glows
        // show through instead of Material's opaque surface painting over them.
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        AutoSphereBackground {
            // Pull-to-refresh repairs rather than re-fetches: the data below is
            // already reactive, but a startup failure can leave the global config
            // or the queue worker unregistered, and this is the user's way out of
            // that without reinstalling.
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.padding(padding),
            ) {
                if (!state.isLoaded) {
                    // Never render the placeholder as fact. "Not connected" with a
                    // queue of zeros is indistinguishable from real data, and
                    // showing it before the queries answer is what made a working
                    // app look broken on roughly every other launch.
                    LoadingState(message = "Loading your dashboard…")
                } else {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ConnectionCard(state = state, onConnectMeta = onConnectMeta)

                        QueueCard(
                            state = state,
                            onRunNow = viewModel::runNow,
                            onBrowseThemes = onBrowseThemes,
                        )

                        RecentActivityCard(state = state)
                    }
                }
            }
        }
    }
}

/** Connection health. Accent shifts with severity so status reads pre-attentively. */
@Composable
private fun ConnectionCard(
    state: DashboardUiState,
    onConnectMeta: () -> Unit,
) {
    val needsAction = !state.isConnected || state.needsReconnectSoon || !state.canPublish

    BentoCard(
        title = when {
            !state.isConnected -> "Not connected"
            state.accounts.size == 1 -> state.focusedAccount?.displayHandle.orEmpty()
            else -> "${state.accounts.size} accounts connected"
        },
        subtitle = when {
            !state.isConnected ->
                "Link a Meta account to publish. Instagram needs a Business or Creator " +
                    "account attached to a Facebook Page."

            state.needsReconnectSoon ->
                "A Meta token expires soon. Reconnect to keep automation running."

            !state.canPublish ->
                "No Instagram Business account is linked yet."

            state.accounts.size == 1 ->
                "Ready to publish to ${state.focusedAccount?.platform?.displayName}."

            else ->
                "Publishing to ${state.accounts.count { it.canPublish }} of " +
                    "${state.accounts.size} accounts."
        },
        accent = if (needsAction) Accents.Review else Accents.Published,
        trailing = {
            StatusPill(
                text = when {
                    !state.isConnected -> "Offline"
                    state.needsReconnectSoon -> "Expiring"
                    !state.canPublish -> "Setup"
                    else -> "Live"
                },
                accent = when {
                    !state.isConnected -> Accents.Failed
                    state.needsReconnectSoon || !state.canPublish -> Accents.Review
                    else -> Accents.Published
                },
            )
        },
    ) {
        if (!state.isConnected || state.needsReconnectSoon) {
            GradientButton(
                text = if (state.isConnected) "Reconnect" else "Connect Meta",
                onClick = onConnectMeta,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The bento grid of queue counts plus the primary action. */
@Composable
private fun QueueCard(
    state: DashboardUiState,
    onRunNow: () -> Unit,
    onBrowseThemes: () -> Unit,
) {
    BentoCard(
        title = "Queue",
        subtitle = if (state.settings.autoPostEnabled) {
            "Auto-posting between ${state.settings.postingWindow.format()}, " +
                "checking every ${state.settings.checkIntervalMinutes} minutes."
        } else {
            "Review mode: posts wait for your approval. Change this in Settings."
        },
        accent = Accents.Pending,
    ) {
        // 2×2 rather than a 4-wide row: at four across, the numbers shrink below
        // comfortable reading size on a small phone.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentStatTile(
                    value = state.pendingCount,
                    label = "Pending",
                    accent = Accents.Pending,
                    modifier = Modifier.weight(1f),
                )
                AccentStatTile(
                    value = state.awaitingApprovalCount,
                    label = "To review",
                    accent = Accents.Review,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentStatTile(
                    value = state.failedCount,
                    label = "Failed",
                    accent = Accents.Failed,
                    modifier = Modifier.weight(1f),
                )
                AccentStatTile(
                    value = state.publishedLast24h,
                    label = "Posted 24h",
                    accent = Accents.Published,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        state.nextScheduled?.let { next ->
            DetailRow("Next up", dashboardFormatter.format(next.scheduledAt))
            Text(
                next.mediaPrompt,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GradientButton(
                // Deliberately stays *enabled* offline, unlike Publish on the
                // draft screen: this enqueues WorkManager unique work carrying a
                // CONNECTED constraint, so the pass really does run on reconnect.
                // Disabling it would hide a capability the app actually has.
                text = when {
                    state.isRunningNow -> "Running…"
                    state.isOffline -> "Queue for reconnect"
                    else -> "Run now"
                },
                onClick = onRunNow,
                enabled = !state.isRunningNow,
                loading = state.isRunningNow,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onBrowseThemes,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
            ) {
                Text("Themes")
            }
        }
    }
}

/** Publish history, each row carrying its outcome as a colour-coded pill. */
@Composable
private fun RecentActivityCard(state: DashboardUiState) {
    BentoCard(
        title = "Recent activity",
        subtitle = if (state.recentPosts.isEmpty()) "Nothing published yet." else null,
        accent = Accents.Generating,
    ) {
        state.recentPosts.take(10).forEach { record ->
            val published = record.outcome == PostOutcome.PUBLISHED

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        record.captionSnapshot.replace('\n', ' '),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill(
                        text = if (published) "Published" else "Failed",
                        accent = if (published) Accents.Published else Accents.Failed,
                    )
                }
                Text(
                    buildString {
                        append(dashboardFormatter.format(record.attemptedAt))
                        record.errorMessage?.let { append(" · $it") }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (published) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        Accents.Failed.on
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
