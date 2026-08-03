package com.autosphere.app.presentation.screens.drafts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.network.NetworkMonitor
import com.autosphere.app.core.network.NetworkStatus
import com.autosphere.app.data.repository.AiProviderResolver
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.model.GeneratedDraft
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.model.PromptStatus
import com.autosphere.app.domain.repository.DraftRepository
import com.autosphere.app.domain.repository.PromptRepository
import com.autosphere.app.domain.usecase.GenerateContentUseCase
import com.autosphere.app.domain.usecase.PublishDraftUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

data class DraftDetailUiState(
    val isLoading: Boolean = true,
    val draft: GeneratedDraft? = null,
    val prompt: PromptItem? = null,
    val caption: String = "",
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val message: String? = null,
    val isDone: Boolean = false,
    val network: NetworkStatus = NetworkStatus.Unknown,
) {
    /** False once the provider-hosted image URL has lapsed. */
    val mediaExpired: Boolean
        get() = draft?.let { !it.isPublishable(Instant.now()) } ?: false

    /**
     * Publishing and regeneration are blocked offline, unlike "Run now" on the
     * dashboard. There is no WorkManager request behind these buttons to resume
     * later — they are direct calls, so pressing them offline can only produce a
     * timeout, and for publishing it would burn a slot against the daily cap.
     */
    val canReachNetwork: Boolean get() = network.isUsable

    val offlineReason: String?
        get() = when {
            network.isOnline && !network.isValidated ->
                "This network isn't reaching the internet."
            !network.isOnline -> "You're offline."
            else -> null
        }
}

/**
 * Review screen logic: edit, regenerate, publish or discard one draft.
 *
 * Publishing routes through the same [PublishDraftUseCase] the background Worker
 * uses, so the rate limit and audit trail apply identically whether a post goes
 * out automatically or because the user tapped a button.
 */
@HiltViewModel
class DraftDetailViewModel @Inject constructor(
    private val drafts: DraftRepository,
    private val prompts: PromptRepository,
    private val publishDraft: PublishDraftUseCase,
    private val generateContent: GenerateContentUseCase,
    private val configRepository: ConfigRepository,
    private val providerResolver: AiProviderResolver,
    networkMonitor: NetworkMonitor,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DraftDetailUiState())
    val uiState: StateFlow<DraftDetailUiState> = _uiState.asStateFlow()

    init {
        // Folded into the single state object rather than exposed as a second
        // flow, so the screen cannot render a stale enabled/disabled button
        // against fresh connectivity.
        viewModelScope.launch {
            networkMonitor.status.collect { status ->
                _uiState.update { it.copy(network = status) }
            }
        }
    }

    fun load(draftId: String) {
        viewModelScope.launch {
            val draft = drafts.getById(draftId)
            val prompt = draft?.let { prompts.getById(it.promptId) }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    draft = draft,
                    prompt = prompt,
                    caption = draft?.caption.orEmpty(),
                    message = if (draft == null) "That draft no longer exists." else null,
                )
            }
        }
    }

    fun onCaptionChanged(value: String) = _uiState.update { it.copy(caption = value) }

    fun saveCaption() {
        val draft = _uiState.value.draft ?: return
        viewModelScope.launch {
            drafts.updateCaption(draft.id, _uiState.value.caption)
            _uiState.update {
                it.copy(
                    draft = draft.copy(caption = it.caption, userEdited = true),
                    message = "Caption saved.",
                )
            }
        }
    }

    /** Approve and publish now, bypassing the schedule. */
    fun publishNow() {
        val state = _uiState.value
        val draft = state.draft ?: return
        val prompt = state.prompt ?: return

        if (!state.canReachNetwork) {
            _uiState.update {
                it.copy(message = "${state.offlineReason} Reconnect and try publishing again.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Publishing…") }

            // Persist any unsaved caption edit first — publishing the on-screen
            // text while storing something else would be a nasty surprise.
            val current = draft.copy(caption = state.caption)
            if (state.caption != draft.caption) {
                drafts.updateCaption(draft.id, state.caption)
            }

            when (val result = publishDraft(prompt, current)) {
                is AppResult.Failure -> _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, message = result.error.userMessage)
                }

                is AppResult.Success -> {
                    drafts.delete(draft.id)
                    _uiState.update {
                        it.copy(isBusy = false, busyMessage = null, isDone = true)
                    }
                }
            }
        }
    }

    /** Re-runs generation — the way to recover an expired image URL. */
    fun regenerate() {
        val state = _uiState.value
        val prompt = state.prompt ?: return

        if (!state.canReachNetwork) {
            _uiState.update {
                it.copy(message = "${state.offlineReason} Reconnect to regenerate this draft.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Regenerating…") }

            // Resolve the provider for the prompt's own account, so regenerating
            // a draft by hand uses the same engine the background pass would.
            val config = prompt.accountId
                ?.let { configRepository.resolveFor(it)?.config }
                ?: configRepository.getGlobalConfig()
            val provider = providerResolver.forConfig(config)

            when (val result = generateContent(prompt, provider, config)) {
                is AppResult.Failure -> _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, message = result.error.userMessage)
                }

                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        draft = result.data,
                        caption = result.data.caption,
                        message = "Regenerated.",
                    )
                }
            }
        }
    }

    /** Discards the draft and marks the prompt skipped so it is not retried. */
    fun discard() {
        val state = _uiState.value
        val draft = state.draft ?: return
        viewModelScope.launch {
            drafts.delete(draft.id)
            state.prompt?.let { prompts.updateStatus(it.id, PromptStatus.SKIPPED) }
            _uiState.update { it.copy(isDone = true) }
        }
    }

    fun consumeMessage() = _uiState.update { it.copy(message = null) }
}
