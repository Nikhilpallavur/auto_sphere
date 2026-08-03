package com.autosphere.app.presentation.screens.themes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.flatMap
import com.autosphere.app.domain.model.ContentTheme
import com.autosphere.app.domain.repository.PromptRepository
import com.autosphere.app.domain.repository.ThemeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ThemeCatalogUiState(
    val themes: List<ContentTheme> = emptyList(),
    val selectedThemeId: String? = null,
    val postCount: Int = 10,
    val spacingHours: Long = 24,
    val isSeeding: Boolean = false,
    val message: String? = null,
    /**
     * Set once prompts have been added, so the screen can leave.
     *
     * The work finishing is not the same as the task finishing: the user came
     * here to fill their queue, and staying on the catalogue afterwards left
     * them to work out on their own that it had succeeded and that they should
     * press back.
     */
    val isDone: Boolean = false,
)

@HiltViewModel
class ThemeCatalogViewModel @Inject constructor(
    private val themes: ThemeRepository,
    private val prompts: PromptRepository,
) : ViewModel() {

    private val local = MutableStateFlow(ThemeCatalogUiState())

    val uiState: StateFlow<ThemeCatalogUiState> =
        combine(themes.observeAll(), local) { list, state ->
            state.copy(themes = list)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ThemeCatalogUiState(),
        )

    fun select(themeId: String) = local.update {
        it.copy(selectedThemeId = if (it.selectedThemeId == themeId) null else themeId)
    }

    fun setPostCount(count: Int) = local.update { it.copy(postCount = count) }

    fun setSpacingHours(hours: Long) = local.update { it.copy(spacingHours = hours) }

    /**
     * Adds the theme's starter pack to the queue.
     *
     * The prompts are built first and persisted second, so a failure mid-way
     * leaves the queue untouched rather than half-seeded.
     */
    fun addToQueue() {
        val state = local.value
        val themeId = state.selectedThemeId ?: return

        viewModelScope.launch {
            local.update { it.copy(isSeeding = true, message = null) }

            val requested = state.postCount
            val result = themes.buildPromptsForTheme(
                themeId = themeId,
                count = requested,
                spacingHours = state.spacingHours,
            ).flatMap { items -> prompts.upsertAll(items) }

            // Adding fewer than asked is normal once most of a pack is queued —
            // prompts are never repeated. Say so, rather than letting the user
            // wonder why they asked for 50 and got 12.
            val added = (result as? AppResult.Success)?.data ?: 0
            if (added in 1 until requested) {
                local.update {
                    it.copy(
                        message = "Added $added new prompts — the rest of this theme is " +
                            "already in your queue.",
                    )
                }
            }

            local.update {
                when (result) {
                    // Stay put on failure — the user needs to see what went
                    // wrong and retry, and navigating away would hide it.
                    is AppResult.Failure -> it.copy(
                        isSeeding = false,
                        message = result.error.userMessage,
                    )

                    // On success leave for the queue. The new prompts appearing
                    // there are the confirmation; a snackbar on a screen the
                    // user no longer needs is not.
                    is AppResult.Success -> it.copy(isSeeding = false, isDone = true)
                }
            }
        }
    }

    fun consumeMessage() = local.update { it.copy(message = null) }
}
