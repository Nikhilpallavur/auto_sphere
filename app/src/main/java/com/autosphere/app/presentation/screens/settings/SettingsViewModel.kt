package com.autosphere.app.presentation.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosphere.app.background.scheduler.QueueScheduler
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.data.local.prefs.ActiveAccountStore
import com.autosphere.app.data.repository.AiProviderResolver
import com.autosphere.app.domain.model.AiProviderType
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.model.ModelPreference
import com.autosphere.app.domain.model.PostingWindow
import com.autosphere.app.domain.model.SocialAccount
import com.autosphere.app.domain.repository.AccountRepository
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.repository.CredentialsRepository
import com.autosphere.app.domain.usecase.DisconnectAccountUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A credential already stored for this scope, safe to render. */
data class SavedApiKey(
    val provider: AiProviderType,
    val alias: String,
    /** Masked, e.g. `AIz••••••••4f2a`. Never the real key. */
    val preview: String,
)

data class SettingsUiState(
    /** Null when the top bar is on "Global / Default". */
    val account: SocialAccount? = null,
    /** The configuration currently being edited — global row or override. */
    val config: AutomationConfig = AutomationConfig(),
    /** True when this account has its own setup. Meaningless in global scope. */
    val usesCustomConfig: Boolean = false,
    val hasApiKey: Boolean = false,
    /** Every provider with a key stored for this scope. */
    val savedKeys: List<SavedApiKey> = emptyList(),
    val apiKeyInput: String = "",
    val isValidatingKey: Boolean = false,
    /** Model ids this key actually supports, pulled live from the provider. */
    val availableModels: List<String> = emptyList(),
    val isLoadingModels: Boolean = false,
    /** Forces the input open even when a key exists ("Replace key"). */
    val isReplacingKey: Boolean = false,
    val message: String? = null,
    /**
     * False until the real configuration has loaded.
     *
     * More than cosmetic here: until this is true the form is showing
     * `AutomationConfig()` defaults, not the user's saved values. Editing any
     * field in that window would persist a default the user never chose, over
     * settings they did — so the form must stay hidden, not merely look busy.
     */
    val isLoaded: Boolean = false,
) {
    /** The stored credential for the provider currently selected. */
    val activeSavedKey: SavedApiKey?
        get() = savedKeys.firstOrNull { it.alias == config.apiKeyAlias }

    /**
     * Hide the input once a key is stored — re-showing an empty box next to a
     * saved key reads as "it didn't work", which is exactly the confusion this
     * replaces.
     */
    val showKeyInput: Boolean
        get() = fieldsEditable && (activeSavedKey == null || isReplacingKey)

    val isGlobalScope: Boolean get() = account == null

    /**
     * In account scope with the override switched off, the fields below show the
     * inherited global values and must be read-only — letting someone edit them
     * would silently rewrite the global setup for every other account.
     */
    val fieldsEditable: Boolean get() = isGlobalScope || usesCustomConfig

    val scopeLabel: String get() = account?.displayHandle ?: "Global / Default"
}

/**
 * Settings for whichever scope the top bar is on.
 *
 * The scope switch is the whole design: in **global** scope every write goes to
 * `GlobalConfigEntity`; in **account** scope with the override on, writes go to
 * that account's `AccountConfigEntity`. With the override off the account simply
 * displays the global values, and flipping the switch is what creates or drops
 * the override row.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val configRepository: ConfigRepository,
    private val accounts: AccountRepository,
    private val credentials: CredentialsRepository,
    private val activeAccountStore: ActiveAccountStore,
    private val providerResolver: AiProviderResolver,
    private val scheduler: QueueScheduler,
    private val disconnectAccountUseCase: DisconnectAccountUseCase,
) : ViewModel() {

    private val local = MutableStateFlow(SettingsUiState())

    /**
     * Results from manual passes that finish from now on. Anchored at
     * construction so WorkManager's replay of an older run cannot surface as if
     * it had just happened.
     */
    private val observingSince = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            scheduler.observeRunNowResults(since = observingSince).collect { message ->
                local.update { it.copy(message = message) }
            }
        }
    }

    /** The account the top bar is pointing at, or null for global scope. */
    private val activeAccount: Flow<SocialAccount?> =
        activeAccountStore.activeAccountId.flatMapLatest { id ->
            if (id == null) flowOf(null) else accounts.observeById(id)
        }

    /**
     * The config to display: the account's override when it has one, otherwise
     * the global row. Re-derived whenever either changes, so toggling the
     * override switch immediately swaps what the form shows.
     */
    private val effectiveConfig: Flow<Pair<AutomationConfig, Boolean>> =
        activeAccount.flatMapLatest { account ->
            when {
                account == null -> configRepository.observeGlobalConfig().map { it to false }
                !account.usesCustomConfig -> configRepository.observeGlobalConfig().map { it to false }
                else -> configRepository.observeAccountConfig(account.id).flatMapLatest { override ->
                    if (override != null) {
                        flowOf(override to true)
                    } else {
                        // Flag set but no row yet — show global until one is written.
                        configRepository.observeGlobalConfig().map { it to false }
                    }
                }
            }
        }

    val uiState: StateFlow<SettingsUiState> = combine(
        activeAccount,
        effectiveConfig,
        local,
    ) { account, (config, isCustom), localState ->
        localState.copy(
            account = account,
            config = config,
            usesCustomConfig = account?.usesCustomConfig ?: false,
        )
    }.flatMapLatest { state ->
        // Key presence is per-scope, so it has to follow the resolved alias.
        // Re-reads the whole saved-key set on every change so a save or delete
        // is reflected immediately rather than on the next screen visit.
        credentials.observeHasApiKey(state.config.apiKeyAlias).map { hasKey ->
            state.copy(
                hasApiKey = hasKey,
                savedKeys = loadSavedKeys(state.account?.id),
                isLoaded = true,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    /**
     * Collects every provider that already has a key saved for this scope.
     *
     * Multiple keys per scope is deliberate: switching an account from OpenAI to
     * Gemini and back should not require re-pasting credentials each time, so
     * each provider keeps its own slot.
     */
    private suspend fun loadSavedKeys(accountId: String?): List<SavedApiKey> {
        val scope = accountId ?: SocialAccount.GLOBAL_SCOPE
        return AiProviderType.entries.mapNotNull { provider ->
            val alias = SocialAccount.apiKeyAliasFor(scope, provider)
            credentials.getApiKeyPreview(alias)?.let { preview ->
                SavedApiKey(provider = provider, alias = alias, preview = preview)
            }
        }
    }

    // ---- Override switch --------------------------------------------------

    /**
     * "Use Global Automation Setup" ⟷ "Use Custom Setup for this Account".
     *
     * Turning it on seeds the override from the *current* global values, so the
     * user starts from what they were already seeing rather than from defaults.
     * Turning it off deletes the row outright — a dormant override waiting to
     * reappear later is a bug factory.
     */
    fun setUsesCustomConfig(useCustom: Boolean) {
        val account = uiState.value.account ?: return
        viewModelScope.launch {
            if (useCustom) {
                val seed = configRepository.getGlobalConfig().copy(
                    // The override gets its own credential slot so the two scopes
                    // never share a key by accident.
                    apiKeyAlias = SocialAccount.apiKeyAliasFor(
                        account.id,
                        configRepository.getGlobalConfig().provider,
                    ),
                )
                configRepository.updateAccountConfig(account.id, seed)
            } else {
                configRepository.clearAccountConfig(account.id)
            }
            rescheduleWorker()
        }
    }

    // ---- Field writes -----------------------------------------------------

    fun setProvider(provider: AiProviderType) = persist { current ->
        current.copy(
            provider = provider,
            // Models and the key alias are provider-specific; carrying the old
            // ones over would produce "model not found" on the next generation.
            textModel = provider.defaultTextModel,
            imageModel = provider.defaultImageModel.orEmpty(),
            customBaseUrl = if (provider == AiProviderType.CUSTOM) current.customBaseUrl else null,
            apiKeyAlias = SocialAccount.apiKeyAliasFor(currentScopeName(), provider),
        )
    }

    fun setCustomBaseUrl(url: String) = persist { it.copy(customBaseUrl = url.trim()) }

    fun setTextModel(model: String) = persist { it.copy(textModel = model.trim()) }

    fun setImageModel(model: String) = persist { it.copy(imageModel = model.trim()) }

    fun setAutoPostEnabled(enabled: Boolean) = persist { it.copy(autoPostEnabled = enabled) }

    fun setGenerationTime(minutesOfDay: Int) =
        persist { it.copy(generationTimeMinutes = minutesOfDay) }

    fun setPostingWindow(window: PostingWindow) = persist { it.copy(postingWindow = window) }

    fun setCheckInterval(minutes: Long) = persist { it.copy(checkIntervalMinutes = minutes) }

    fun setDailyLimit(limit: Int) = persist { it.copy(dailyPostLimit = limit) }

    fun setCustomThemeTag(tag: String?) = persist { it.copy(customThemeTag = tag) }

    /**
     * Routes a write to the correct row and re-registers the Worker.
     *
     * Doing both here is what keeps the UI and the background schedule in sync;
     * an earlier version updated settings in one place and the schedule in
     * another, which meant changing the interval had no effect until restart.
     */
    private fun persist(transform: (AutomationConfig) -> AutomationConfig) {
        val state = uiState.value

        // Refuse to write from a form that is still showing defaults. The screen
        // hides the fields until then, but this is the guard that actually
        // matters: a write in that window would overwrite the user's saved
        // configuration with values they never chose.
        if (!state.isLoaded) return

        if (!state.fieldsEditable) {
            local.update {
                it.copy(message = "Turn on \"Custom setup\" to change this account's settings.")
            }
            return
        }

        viewModelScope.launch {
            val updated = transform(state.config)
            val account = state.account

            val result = if (account == null) {
                configRepository.updateGlobalConfig(updated)
            } else {
                configRepository.updateAccountConfig(account.id, updated)
            }

            if (result is AppResult.Failure) {
                local.update { it.copy(message = result.error.userMessage) }
                return@launch
            }
            rescheduleWorker()
        }
    }

    private suspend fun rescheduleWorker() {
        scheduler.schedule(configRepository.getGlobalConfig())
    }

    private fun currentScopeName(): String =
        uiState.value.account?.id ?: SocialAccount.GLOBAL_SCOPE

    // ---- API key ----------------------------------------------------------

    fun onApiKeyInputChanged(value: String) = local.update { it.copy(apiKeyInput = value) }

    /** Saves the key for the current scope, then spends one call proving it works. */
    fun saveApiKey() {
        val state = uiState.value
        val key = state.apiKeyInput.trim()
        if (key.isBlank()) {
            local.update { it.copy(message = "Paste an API key first.") }
            return
        }

        viewModelScope.launch {
            local.update { it.copy(isValidatingKey = true) }
            credentials.saveApiKey(state.config.apiKeyAlias, key)

            val provider = providerResolver.forConfig(state.config)
            val message = when (val result = provider.validateApiKey()) {
                is AppResult.Failure -> {
                    // Don't leave a key we know is bad — it would fail silently
                    // in the background hours later.
                    credentials.removeApiKey(state.config.apiKeyAlias)
                    "That key was rejected: ${result.error.userMessage}"
                }

                is AppResult.Success -> "API key saved and verified."
            }

            local.update {
                it.copy(
                    isValidatingKey = false,
                    apiKeyInput = "",
                    // Collapse the input again; the saved-key row takes over.
                    isReplacingKey = false,
                    message = message,
                )
            }
        }
    }

    /**
     * Asks the provider which models this key can use.
     *
     * The alternative — trusting a hardcoded default — is what produced
     * *"models/gemini-1.5-flash is not found"* after Google retired it: a
     * failure that only surfaced once generation ran, long after setup.
     */
    fun loadAvailableModels() {
        val config = uiState.value.config
        viewModelScope.launch {
            local.update { it.copy(isLoadingModels = true) }

            val provider = providerResolver.forConfig(config)
            when (val result = provider.listTextModels()) {
                is AppResult.Failure -> local.update {
                    it.copy(isLoadingModels = false, message = result.error.userMessage)
                }

                is AppResult.Success -> {
                    // Upgrade the model if the compiled-in default is no longer
                    // the best this key can reach. Shipping a hardcoded id is
                    // what left users on an old Gemini after Google moved on;
                    // resolving it from the live list means the next release
                    // picks itself up without a code change.
                    val best = ModelPreference.best(
                        available = result.data,
                        tier = ModelPreference.Tier.FAST,
                        fallback = null,
                    )
                    val upgraded = best?.takeIf { it != config.textModel }

                    local.update {
                        it.copy(
                            isLoadingModels = false,
                            availableModels = result.data,
                            message = when {
                                result.data.isEmpty() -> "That key returned no usable text models."
                                upgraded != null -> "Switched to $upgraded — the newest model this key supports."
                                else -> "Found ${result.data.size} model(s). You're on the newest."
                            },
                        )
                    }

                    if (upgraded != null) setTextModel(upgraded)
                }
            }
        }
    }

    /** Re-opens the input over an existing key. */
    fun startReplacingKey() = local.update { it.copy(isReplacingKey = true, apiKeyInput = "") }

    fun cancelReplacingKey() = local.update { it.copy(isReplacingKey = false, apiKeyInput = "") }

    /** Deletes a specific stored key — used by the per-provider delete button. */
    fun deleteApiKey(alias: String) {
        viewModelScope.launch {
            credentials.removeApiKey(alias)
            local.update { it.copy(message = "API key removed.", isReplacingKey = false) }
        }
    }

    fun clearApiKey() = deleteApiKey(uiState.value.config.apiKeyAlias)

    // ---- Account actions ---------------------------------------------------

    /**
     * Removes the account in scope. Delegates to [DisconnectAccountUseCase] so
     * this and the connect screen cannot clear different subsets of state.
     */
    fun disconnectAccount() {
        val account = uiState.value.account ?: return
        viewModelScope.launch {
            val message = when (val result = disconnectAccountUseCase(account.id)) {
                is AppResult.Failure -> result.error.userMessage
                is AppResult.Success -> "Disconnected ${account.displayHandle}."
            }
            local.update { it.copy(message = message) }
        }
    }

    fun runNow() {
        scheduler.runNow()
        local.update { it.copy(message = "Running a queue pass…") }
    }

    fun consumeMessage() = local.update { it.copy(message = null) }
}
