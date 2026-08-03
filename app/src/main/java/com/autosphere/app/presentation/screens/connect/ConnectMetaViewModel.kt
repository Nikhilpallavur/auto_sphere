package com.autosphere.app.presentation.screens.connect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.data.local.prefs.ActiveAccountStore
import com.autosphere.app.data.remote.meta.MetaAuthManager
import com.autosphere.app.domain.model.MetaConnection
import com.autosphere.app.domain.model.SocialAccount
import com.autosphere.app.domain.model.SocialPlatform
import com.autosphere.app.background.scheduler.QueueScheduler
import com.autosphere.app.domain.repository.AccountRepository
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.repository.CredentialsRepository
import com.autosphere.app.domain.repository.MetaPageOption
import com.autosphere.app.domain.repository.PublishingRepository
import com.autosphere.app.domain.usecase.DisconnectAccountUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** Which branded button started the flow — only affects wording and filtering. */
enum class ConnectIntent { FACEBOOK, INSTAGRAM }

/**
 * Where the connect flow currently is.
 *
 * [LAUNCHING] specifically means "handed off to Meta, nothing back yet". It is
 * the only phase that can be abandoned without the SDK telling us — the user can
 * simply press back out of the Custom Tab — so it is the only one the screen
 * resets on resume.
 */
enum class ConnectPhase { IDLE, LAUNCHING, VERIFYING }

data class ConnectUiState(
    val isConfigured: Boolean = true,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val accountOptions: List<MetaPageOption> = emptyList(),
    /**
     * The in-flight login being set up, or null when none is.
     *
     * Transient by design: this is the staged connection between Meta returning
     * a token and the user picking a destination. It is **not** the list of
     * connected accounts — that is [connectedAccounts], read from the accounts
     * table. Conflating the two is what previously let the screen claim to be
     * connected after the account had been deleted elsewhere.
     */
    val connection: MetaConnection? = null,
    /** Accounts actually connected, straight from the source of truth. */
    val connectedAccounts: List<SocialAccount> = emptyList(),
    val intent: ConnectIntent = ConnectIntent.INSTAGRAM,
    val phase: ConnectPhase = ConnectPhase.IDLE,
    /** Advanced accordion — collapsed by default. */
    val advancedExpanded: Boolean = false,
    val manualToken: String = "",
    val isDone: Boolean = false,
) {
    /** Instagram flow hides Pages with no linked IG account; they cannot help. */
    val visibleOptions: List<MetaPageOption>
        get() = accountOptions
}

/**
 * Drives the Meta connect flow.
 *
 * Three entry points, all converging on [onAccessToken]:
 *  1. **Continue with Facebook** / **Connect Instagram Business** — the Login
 *     SDK returns a long-lived token; the user never sees it.
 *  2. A token pasted in the collapsed Advanced section, for developers testing
 *     before App Review grants `instagram_content_publish`.
 *
 * The ViewModel deliberately knows nothing about the SDK's Activity plumbing —
 * the screen owns the result contract and calls [onLoginSucceeded].
 */
@HiltViewModel
class ConnectMetaViewModel @Inject constructor(
    private val credentials: CredentialsRepository,
    private val publishing: PublishingRepository,
    private val accounts: AccountRepository,
    private val activeAccountStore: ActiveAccountStore,
    private val authManager: MetaAuthManager,
    private val disconnectAccountUseCase: DisconnectAccountUseCase,
    private val configRepository: ConfigRepository,
    private val scheduler: QueueScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ConnectUiState(isConfigured = authManager.isConfigured),
    )
    val uiState: StateFlow<ConnectUiState> = _uiState.asStateFlow()

    /** Pending "did the login actually come back?" check — see [onScreenResumed]. */
    private var resumeCheckJob: Job? = null

    init {
        // Connected accounts come from the accounts table and nowhere else, so a
        // disconnect performed on any other screen is reflected here
        // immediately. The screen deliberately does *not* restore staged login
        // state on open: an abandoned OAuth round-trip used to leave a staged
        // blob that made this screen report a connection that did not exist.
        viewModelScope.launch {
            accounts.observeAll().collect { rows ->
                _uiState.update { it.copy(connectedAccounts = rows) }
            }
        }
    }

    /**
     * Initializes the Login SDK if the build is configured for it.
     *
     * The screen **must** call this before touching `LoginManager`: the SDK
     * throws `FacebookSdkNotInitializedException` from `getInstance()` when no
     * App ID is present, which would crash the process during composition
     * rather than showing the Advanced fallback.
     */
    fun ensureSdkReady(): Boolean = authManager.ensureInitialized()

    /** Precise description of any missing Meta credential, or null when set up. */
    val configurationHint: String? get() = authManager.configurationHint

    /**
     * Called before launching the SDK. Returns the permissions to request, or
     * null when the build has no Meta credentials — in which case the UI points
     * the user at the Advanced section instead of opening a doomed login.
     */
    fun prepareLogin(intent: ConnectIntent): List<String>? {
        if (!authManager.ensureInitialized()) {
            _uiState.update {
                it.copy(
                    isConfigured = false,
                    errorMessage = authManager.configurationHint,
                )
            }
            return null
        }

        _uiState.update {
            it.copy(
                intent = intent,
                isBusy = true,
                phase = ConnectPhase.LAUNCHING,
                errorMessage = null,
                statusMessage = "Opening Meta login…",
            )
        }
        return when (intent) {
            ConnectIntent.FACEBOOK -> authManager.permissions
            ConnectIntent.INSTAGRAM -> authManager.instagramPermissions
        }
    }

    /** Login SDK succeeded. [expiresAtEpochMs] is ~60 days out for mobile logins. */
    fun onLoginSucceeded(token: String, expiresAtEpochMs: Long?) {
        onAccessToken(
            token = token,
            expiresAt = expiresAtEpochMs
                ?.takeIf { it > 0 }
                ?.let(Instant::ofEpochMilli),
        )
    }

    fun onLoginCancelled() {
        _uiState.update {
            it.copy(
                isBusy = false,
                phase = ConnectPhase.IDLE,
                statusMessage = null,
                errorMessage = "Login was cancelled.",
            )
        }
    }

    fun onLoginFailed(message: String?) {
        _uiState.update {
            it.copy(
                isBusy = false,
                phase = ConnectPhase.IDLE,
                statusMessage = null,
                errorMessage = message ?: "Meta login failed. Please try again.",
            )
        }
    }

    /**
     * The screen came back to the foreground.
     *
     * Backing out of the Custom Tab — or Meta showing its own error page and the
     * user pressing back — produces no SDK callback at all, which would otherwise
     * leave the buttons spinning and disabled until the app was restarted. Only
     * [ConnectPhase.LAUNCHING] is reset; a login that already returned a token is
     * mid-verification and must be left alone.
     */
    fun onScreenResumed() {
        if (_uiState.value.phase != ConnectPhase.LAUNCHING) return

        // The SDK delivers its result through `onActivityResult`, which is not
        // reliably ordered against ON_RESUME across devices and launch modes
        // (Facebook app vs. Custom Tab vs. a configuration change mid-flow).
        // Declaring failure the instant we resume therefore blamed logins that
        // were about to succeed — the connect screen showed "Meta didn't
        // complete the login" while the token was already being verified, which
        // is a large part of why connecting worked only sometimes.
        //
        // Re-check after a short grace period instead, and give up only if the
        // callback genuinely never arrived.
        resumeCheckJob?.cancel()
        resumeCheckJob = viewModelScope.launch {
            delay(RESUME_GRACE_MS)
            if (_uiState.value.phase != ConnectPhase.LAUNCHING) return@launch

            _uiState.update {
                it.copy(
                    isBusy = false,
                    phase = ConnectPhase.IDLE,
                    statusMessage = null,
                    errorMessage = "Meta didn't complete the login. If you saw an error page, check " +
                        "that this app's package name and key hash are registered in the Meta dashboard.",
                )
            }
        }
    }

    // ---- Advanced (developer) path ---------------------------------------

    fun toggleAdvanced() {
        _uiState.update { it.copy(advancedExpanded = !it.advancedExpanded) }
    }

    fun onManualTokenChanged(value: String) {
        _uiState.update { it.copy(manualToken = value) }
    }

    fun submitManualToken() {
        val token = _uiState.value.manualToken.trim()
        if (token.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Paste an access token first.") }
            return
        }
        // Manually-issued tokens carry no expiry we can read without the app
        // secret, so we record none and let the Graph API reject it when it dies.
        onAccessToken(token, expiresAt = null)
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    // ---- Shared tail ------------------------------------------------------

    /**
     * Resolves the token owner, stores the credential, then loads the accounts
     * it can publish to. The user picks one in [selectAccount].
     */
    private fun onAccessToken(token: String, expiresAt: Instant?) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    phase = ConnectPhase.VERIFYING,
                    errorMessage = null,
                    statusMessage = "Verifying with Meta…",
                )
            }

            val owner = when (val result = publishing.fetchTokenOwner(token)) {
                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = null,
                            errorMessage = result.error.userMessage,
                        )
                    }
                    return@launch
                }

                is AppResult.Success -> result.data
            }

            val connection = owner.copy(expiresAt = expiresAt)

            when (val saved = credentials.saveStagedCredentials(token, connection)) {
                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = null,
                            errorMessage = saved.error.userMessage,
                        )
                    }
                    return@launch
                }

                is AppResult.Success -> Unit
            }

            _uiState.update {
                it.copy(connection = connection, statusMessage = "Loading your accounts…")
            }

            when (val options = publishing.fetchAccountOptions(token)) {
                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = null,
                        errorMessage = options.error.userMessage,
                    )
                }

                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = null,
                        accountOptions = options.data,
                        errorMessage = if (options.data.isEmpty()) {
                            "That login administers no Facebook Pages. Instagram publishing needs " +
                                "a Business or Creator account linked to a Page."
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    /**
     * Persists the chosen destination as a first-class account: the token moves
     * into that account's own SecureStorage slot, the row is written with the
     * profile handle and avatar, and the top-bar switcher is pointed at it.
     */
    fun selectAccount(option: MetaPageOption) {
        val current = _uiState.value.connection ?: return
        viewModelScope.launch {
            val updated = current.copy(
                pageId = option.pageId,
                pageName = option.pageName,
                instagramBusinessAccountId = option.instagramBusinessAccountId,
                instagramUsername = option.instagramUsername,
            )

            when (val result = credentials.updateStagedConnection(updated)) {
                is AppResult.Failure -> {
                    _uiState.update { it.copy(errorMessage = result.error.userMessage) }
                    return@launch
                }

                is AppResult.Success -> Unit
            }

            val token = credentials.getStagedAccessToken()
            if (token == null) {
                _uiState.update {
                    it.copy(errorMessage = "The access token was lost. Please connect again.")
                }
                return@launch
            }

            // Keyed on the remote id so reconnecting the same account updates the
            // existing row instead of adding a duplicate to the switcher.
            val accountId = option.instagramBusinessAccountId ?: option.pageId
            val isInstagram = option.instagramBusinessAccountId != null

            val account = SocialAccount(
                id = accountId,
                platform = if (isInstagram) SocialPlatform.INSTAGRAM else SocialPlatform.FACEBOOK_PAGE,
                profileName = option.instagramUsername ?: option.pageName,
                avatarUrl = option.avatarUrl,
                oauthTokenKey = SocialAccount.tokenKeyFor(accountId),
                remoteUserId = option.instagramBusinessAccountId ?: option.pageId,
                pageId = option.pageId,
                tokenExpiresAt = updated.expiresAt,
            )

            when (val saved = accounts.upsert(account, token)) {
                is AppResult.Failure -> _uiState.update {
                    it.copy(errorMessage = saved.error.userMessage)
                }

                is AppResult.Success -> {
                    activeAccountStore.setActiveAccount(account.id)

                    // Re-register the periodic pass. `DisconnectAccountUseCase`
                    // cancels it when the last account goes, so without this a
                    // disconnect-then-reconnect left automation switched off
                    // until the app was restarted or a setting was changed.
                    scheduler.schedule(configRepository.getGlobalConfig())

                    // The account row now owns this login: the token lives in
                    // the account's own slot and the row is the source of truth.
                    // Clearing staging here is what stops a stale blob
                    // outliving the flow and being mistaken for a connection.
                    credentials.clearMetaStaging()

                    _uiState.update {
                        it.copy(
                            connection = null,
                            accountOptions = emptyList(),
                            isDone = true,
                            statusMessage = null,
                        )
                    }
                }
            }
        }
    }

    /**
     * Disconnects a connected account.
     *
     * Delegates to [DisconnectAccountUseCase] so this screen and Settings remove
     * exactly the same state. The account list refreshes itself through the
     * `observeAll` subscription — there is no local state to update here, which
     * is precisely the property that makes the two screens agree.
     */
    fun disconnect(accountId: String) {
        viewModelScope.launch {
            when (val result = disconnectAccountUseCase(accountId)) {
                is AppResult.Failure -> _uiState.update {
                    it.copy(errorMessage = result.error.userMessage)
                }

                is AppResult.Success -> _uiState.update {
                    it.copy(connection = null, accountOptions = emptyList(), errorMessage = null)
                }
            }
        }
    }

    private companion object {
        /**
         * How long to wait for the SDK callback after resuming before treating a
         * login as abandoned. Long enough to cover the callback landing a beat
         * after ON_RESUME, short enough that a genuine back-press still feels
         * like an immediate response.
         */
        const val RESUME_GRACE_MS = 800L
    }
}
