package com.autosphere.app.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosphere.app.core.network.NetworkMonitor
import com.autosphere.app.core.network.NetworkStatus
import com.autosphere.app.data.local.prefs.ActiveAccountStore
import com.autosphere.app.domain.model.SocialAccount
import com.autosphere.app.domain.repository.AccountRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * State of the global account context shown in the top bar.
 *
 * @property activeAccountId null means "Global / Default".
 */
data class AppShellUiState(
    val accounts: List<SocialAccount> = emptyList(),
    val activeAccountId: String? = null,
    /** Drives the global connectivity banner. */
    val network: NetworkStatus = NetworkStatus.Unknown,
) {
    val activeAccount: SocialAccount?
        get() = accounts.firstOrNull { it.id == activeAccountId }

    val isGlobal: Boolean get() = activeAccount == null
}

/**
 * Owns the active-account selection for the whole app.
 *
 * Scoped to the Activity rather than to a nav destination, so switching tabs
 * keeps the selection and every tab reads the same value — that is what makes
 * the switcher "global context" instead of four independent filters.
 */
@HiltViewModel
class AppShellViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val activeAccountStore: ActiveAccountStore,
    networkMonitor: NetworkMonitor,
) : ViewModel() {

    val uiState: StateFlow<AppShellUiState> = combine(
        accounts.observeActive(),
        activeAccountStore.activeAccountId,
        // Lives in the shell rather than per-screen so connectivity is reported
        // once, consistently, on every destination — including pushed detail
        // screens that own their own top bar.
        networkMonitor.status,
    ) { accountList, activeId, network ->
        AppShellUiState(
            accounts = accountList,
            // Self-heal: if the stored id no longer resolves (account deleted on
            // another screen), fall back to Global instead of showing a blank
            // context with an empty queue.
            activeAccountId = activeId?.takeIf { id -> accountList.any { it.id == id } },
            network = network,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppShellUiState(),
    )

    fun selectAccount(accountId: String?) {
        viewModelScope.launch { activeAccountStore.setActiveAccount(accountId) }
    }
}
