package com.autosphere.app.presentation.screens.drafts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosphere.app.data.local.prefs.ActiveAccountStore
import com.autosphere.app.domain.model.GeneratedDraft
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.repository.DraftRepository
import com.autosphere.app.domain.repository.PromptRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** A draft paired with the prompt that produced it. */
data class DraftListItem(
    val draft: GeneratedDraft,
    val prompt: PromptItem?,
)

data class DraftsUiState(
    val items: List<DraftListItem> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class DraftsViewModel @Inject constructor(
    drafts: DraftRepository,
    prompts: PromptRepository,
    activeAccountStore: ActiveAccountStore,
) : ViewModel() {

    /**
     * Joined in memory rather than with a Room `@Relation` because the two
     * tables are observed independently elsewhere, and the draft list is small
     * (it only ever holds items awaiting review).
     *
     * Scoping happens on the prompt's `accountId`, since a draft inherits its
     * account from the prompt that produced it.
     */
    val uiState: StateFlow<DraftsUiState> = combine(
        drafts.observeAll(),
        prompts.observeAll(),
        activeAccountStore.activeAccountId,
    ) { draftList, promptList, activeAccountId ->
        val byId = promptList.associateBy { it.id }
        val items = draftList
            .map { DraftListItem(it, byId[it.promptId]) }
            .filter { item ->
                // Global context shows everything; an account context shows its
                // own drafts plus unassigned ones.
                activeAccountId == null ||
                    item.prompt?.accountId == activeAccountId ||
                    item.prompt?.accountId == null
            }

        DraftsUiState(items = items, isLoading = false)
    }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DraftsUiState(),
        )
}
