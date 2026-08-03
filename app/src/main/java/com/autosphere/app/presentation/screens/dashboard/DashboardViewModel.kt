package com.autosphere.app.presentation.screens.dashboard

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosphere.app.background.scheduler.QueueScheduler
import com.autosphere.app.core.network.NetworkMonitor
import com.autosphere.app.core.network.NetworkStatus
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.model.MetaConnection
import com.autosphere.app.domain.model.PostRecord
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.model.PromptStatus
import com.autosphere.app.data.local.prefs.ActiveAccountStore
import com.autosphere.app.domain.model.SocialAccount
import com.autosphere.app.domain.repository.AccountRepository
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.repository.PostHistoryRepository
import com.autosphere.app.domain.repository.PromptRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

data class DashboardUiState(
    /** Active publishing accounts — the source of truth since multi-account. */
    val accounts: List<SocialAccount> = emptyList(),
    val activeAccountId: String? = null,
    /** Global automation setup; per-account overrides are shown in Settings. */
    val settings: AutomationConfig = AutomationConfig(),
    val statusCounts: Map<PromptStatus, Int> = emptyMap(),
    val nextScheduled: PromptItem? = null,
    val recentPosts: List<PostRecord> = emptyList(),
    val publishedLast24h: Int = 0,
    val isRunningNow: Boolean = false,
    /**
     * Device connectivity. "Run now" stays enabled while offline — WorkManager's
     * CONNECTED constraint means the pass really does run on reconnect — but the
     * button says so instead of leaving the user staring at a spinner.
     */
    val network: NetworkStatus = NetworkStatus.Unknown,
    /**
     * False until every source flow has produced a value.
     *
     * Without this the screen cannot tell "no accounts" from "the accounts
     * query hasn't answered yet", because both look like an empty list. It
     * rendered the placeholder as fact — a confident "Not connected" with a
     * queue of zeros — while the real data was still loading, and `combine`
     * only emits once *all* its sources have. `WhileSubscribed` then replays
     * that placeholder every time the tab is revisited after a pause, which is
     * what made the app look like it worked only some of the time.
     */
    val isLoaded: Boolean = false,
) {
    /** The account the top bar points at, or the first one in Global scope. */
    val focusedAccount: SocialAccount?
        get() = accounts.firstOrNull { it.id == activeAccountId } ?: accounts.firstOrNull()

    val isConnected: Boolean get() = accounts.isNotEmpty()

    /** True when at least one account can actually reach Instagram. */
    val canPublish: Boolean get() = accounts.any { it.canPublish }

    val needsReconnectSoon: Boolean
        get() = accounts.any { account ->
            account.tokenExpiresAt?.isBefore(
                Instant.now().plus(MetaConnection.RENEWAL_WARNING_WINDOW),
            ) == true
        }

    val isOffline: Boolean get() = !network.isUsable

    val pendingCount: Int get() = statusCounts[PromptStatus.PENDING] ?: 0
    val awaitingApprovalCount: Int get() = statusCounts[PromptStatus.AWAITING_APPROVAL] ?: 0
    val failedCount: Int get() = statusCounts[PromptStatus.FAILED] ?: 0
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    prompts: PromptRepository,
    history: PostHistoryRepository,
    accounts: AccountRepository,
    activeAccountStore: ActiveAccountStore,
    private val configRepository: ConfigRepository,
    private val scheduler: QueueScheduler,
    private val networkMonitor: NetworkMonitor,
) : ViewModel() {

    /**
     * Outcome of the most recent manual pass, for the snackbar.
     *
     * Held apart from [uiState] rather than folded into the `combine` below
     * because it is a one-shot event, not state: it is consumed once shown, and
     * re-emitting it on every unrelated dashboard update would make the
     * snackbar reappear.
     */
    private val _runMessage = MutableStateFlow<String?>(null)
    val runMessage: StateFlow<String?> = _runMessage.asStateFlow()

    /** Drives the pull-to-refresh indicator. */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** Anchors result observation so WorkManager cannot replay an older run. */
    private val observingSince = System.currentTimeMillis()

    /**
     * Rolling count of posts published in the last 24 hours.
     *
     * The window is re-anchored on a timer rather than captured once. Passing
     * `Instant.now()` straight into the query evaluated it a single time, when
     * the ViewModel was constructed — so the "last 24h" figure was really
     * "since whenever this screen first opened" and drifted further from the
     * truth the longer the app stayed alive.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val publishedLast24h: Flow<Int> = flow {
        while (true) {
            emit(Instant.now())
            delay(WINDOW_REFRESH_INTERVAL_MS)
        }
    }.flatMapLatest { now ->
        history.observePublishedCountSince(now.minus(Duration.ofHours(24)))
    }

    init {
        viewModelScope.launch {
            scheduler.observeRunNowResults(since = observingSince).collect {
                _runMessage.value = it
            }
        }
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        // Reads the accounts table, not the transient single-connection blob.
        // That blob is only a staging area during login — `fetchTokenOwner`
        // clears its Instagram id at the *start* of every attempt, so a login
        // that was begun and abandoned made the dashboard claim nothing was
        // linked while the account row was perfectly intact.
        accounts.observeActive(),
        activeAccountStore.activeAccountId,
        // Reads the Room-backed global config, the same row Settings writes and
        // the Worker resolves against — so the three can never disagree.
        configRepository.observeGlobalConfig(),
        prompts.observeStatusCounts(),
        prompts.observeNextScheduled(),
        history.observeRecent(limit = 20),
        publishedLast24h,
        scheduler.observeRunNowInProgress(),
        networkMonitor.status,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        DashboardUiState(
            accounts = values[0] as List<SocialAccount>,
            activeAccountId = values[1] as String?,
            settings = values[2] as AutomationConfig,
            statusCounts = values[3] as Map<PromptStatus, Int>,
            nextScheduled = values[4] as PromptItem?,
            recentPosts = values[5] as List<PostRecord>,
            publishedLast24h = values[6] as Int,
            isRunningNow = values[7] as Boolean,
            network = values[8] as NetworkStatus,
            // Reaching this lambda at all means every source has emitted.
            isLoaded = true,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(),
    )

    /**
     * "Run now".
     *
     * Still enqueues while offline rather than refusing: the request carries
     * WorkManager's `NetworkType.CONNECTED` constraint, so it genuinely does run
     * the moment connectivity returns. What changes is that the user is told
     * that, instead of watching a spinner with no explanation — the old
     * behaviour was indistinguishable from the button being broken.
     */
    fun runNow() {
        scheduler.runNow()
        if (!networkMonitor.isOnline) {
            _runMessage.value = "You're offline — this pass will start as soon as you reconnect."
        }
    }

    fun consumeRunMessage() {
        _runMessage.value = null
    }

    /**
     * Pull-to-refresh.
     *
     * The dashboard's data is Room-backed and already reactive, so there is
     * nothing to re-fetch — what this actually does is **repair**. If startup
     * failed to create the global config row or to register the queue worker,
     * the app looks connected but never automates anything, and until now the
     * only cure was reinstalling. Pulling down re-runs both steps.
     */
    fun refresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true

        viewModelScope.launch {
            try {
                configRepository.ensureGlobalConfig()
                scheduler.schedule(configRepository.getGlobalConfig())
                _runMessage.value = "Automation re-checked and up to date."
            } catch (e: Exception) {
                Log.e(TAG, "Refresh failed", e)
                _runMessage.value = "Couldn't refresh. Please try again."
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private companion object {
        const val TAG = "DashboardViewModel"

        /** How often the rolling 24h window is re-anchored. */
        const val WINDOW_REFRESH_INTERVAL_MS = 60_000L
    }
}
