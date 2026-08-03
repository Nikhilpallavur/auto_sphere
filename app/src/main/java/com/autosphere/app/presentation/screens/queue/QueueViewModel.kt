package com.autosphere.app.presentation.screens.queue

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.data.importer.UriContentReader
import com.autosphere.app.data.local.prefs.ActiveAccountStore
import com.autosphere.app.data.repository.AiProviderResolver
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.usecase.GenerateContentUseCase
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.model.PromptStatus
import com.autosphere.app.domain.repository.AccountRepository
import com.autosphere.app.domain.repository.PromptRepository
import com.autosphere.app.domain.usecase.ImportPromptQueueUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class QueueUiState(
    val prompts: List<PromptItem> = emptyList(),
    val filter: PromptStatus? = null,
    val isImporting: Boolean = false,
    val message: String? = null,
    /** Non-null when the queue is scoped to one account, e.g. "Showing @anime_feed". */
    val scopeLabel: String? = null,
    /**
     * False until the Room query has answered.
     *
     * An empty list means "you have no prompts" and is rendered as such. Before
     * the query returns the list is *also* empty, so without this the screen
     * told users their queue was empty while it was still loading — and again
     * every time they returned to the tab after `WhileSubscribed` had let the
     * flow lapse.
     */
    val isLoaded: Boolean = false,
)

@HiltViewModel
class QueueViewModel @Inject constructor(
    private val prompts: PromptRepository,
    private val accounts: AccountRepository,
    private val activeAccountStore: ActiveAccountStore,
    private val importQueue: ImportPromptQueueUseCase,
    private val fileReader: UriContentReader,
    private val configRepository: ConfigRepository,
    private val providerResolver: AiProviderResolver,
    private val generateContent: GenerateContentUseCase,
) : ViewModel() {

    private val filter = MutableStateFlow<PromptStatus?>(null)
    private val transient = MutableStateFlow(QueueUiState())

    /**
     * Re-subscribes to a different Room query whenever the top-bar context
     * changes. `flatMapLatest` cancels the previous query, so switching accounts
     * cannot leave two collectors racing to publish stale lists.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val scopedPrompts: Flow<List<PromptItem>> =
        activeAccountStore.activeAccountId.flatMapLatest { accountId ->
            if (accountId == null) prompts.observeAll() else prompts.observeByAccount(accountId)
        }

    private val scopeLabel: Flow<String?> = combine(
        activeAccountStore.activeAccountId,
        accounts.observeActive(),
    ) { accountId, list ->
        list.firstOrNull { it.id == accountId }?.let { "Showing ${it.displayHandle}" }
    }

    val uiState: StateFlow<QueueUiState> =
        combine(scopedPrompts, scopeLabel, filter, transient) { all, label, activeFilter, local ->
            local.copy(
                prompts = if (activeFilter == null) all else all.filter { it.status == activeFilter },
                filter = activeFilter,
                scopeLabel = label,
                isLoaded = true,
            )
        }.stateIn(
            scope = viewModelScope,
            // 5s keeps the Room query alive across a configuration change instead
            // of tearing it down and re-running it on every rotation.
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = QueueUiState(),
        )

    fun setFilter(status: PromptStatus?) {
        filter.value = status
    }

    /**
     * Imports a queue file into the *current* context: items are tagged with the
     * active account, or left global when the switcher is on "Global / Default".
     */
    fun importFrom(uri: Uri) {
        viewModelScope.launch {
            transient.update { it.copy(isImporting = true, message = null) }
            val targetAccountId = activeAccountStore.get()

            val content = when (val read = fileReader.readText(uri)) {
                is AppResult.Failure -> {
                    transient.update {
                        it.copy(isImporting = false, message = read.error.userMessage)
                    }
                    return@launch
                }

                is AppResult.Success -> read.data
            }

            val message = when (val result = importQueue(content, targetAccountId)) {
                is AppResult.Failure -> result.error.userMessage
                is AppResult.Success -> buildString {
                    append("Imported ${result.data.imported} prompt(s)")
                    result.data.queueName?.let { append(" from \"$it\"") }
                    if (result.data.skipped.isNotEmpty()) {
                        append(". ${result.data.skipped.size} item(s) skipped.")
                    }
                }
            }

            transient.update { it.copy(isImporting = false, message = message) }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch { prompts.delete(id) }
    }

    fun clearQueue() {
        viewModelScope.launch {
            prompts.deleteAll()
            transient.update { it.copy(message = "Queue cleared.") }
        }
    }

    /** Puts a failed or skipped item back in line for the next pass. */
    fun retry(id: String) {
        viewModelScope.launch {
            prompts.updateStatus(id, PromptStatus.PENDING, null)
        }
    }

    /**
     * Generates this item's content immediately, ignoring its schedule.
     *
     * Deliberately stops at the draft — it never publishes. This is the "does my
     * prompt actually produce something good?" loop, and it should cost one AI
     * call, not a post on a real audience's feed.
     */
    fun generateNow(id: String) {
        viewModelScope.launch {
            val prompt = prompts.getById(id) ?: return@launch

            transient.update { it.copy(isImporting = true, message = "Generating…") }
            prompts.updateStatus(id, PromptStatus.GENERATING)

            val config = prompt.accountId
                ?.let { configRepository.resolveFor(it)?.config }
                ?: configRepository.getGlobalConfig()
            val provider = providerResolver.forConfig(config)

            val message = when (val result = generateContent(prompt, provider, config)) {
                is AppResult.Failure -> {
                    prompts.updateStatus(id, PromptStatus.PENDING, result.error.userMessage)
                    result.error.userMessage
                }

                is AppResult.Success -> {
                    prompts.updateStatus(id, PromptStatus.AWAITING_APPROVAL)
                    "Draft ready — open the Drafts tab to review it."
                }
            }

            transient.update { it.copy(isImporting = false, message = message) }
        }
    }

    fun consumeMessage() {
        transient.update { it.copy(message = null) }
    }
}
