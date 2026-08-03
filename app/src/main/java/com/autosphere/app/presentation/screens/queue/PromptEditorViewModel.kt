package com.autosphere.app.presentation.screens.queue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.ContentTheme
import com.autosphere.app.domain.model.MediaType
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.repository.PromptRepository
import com.autosphere.app.domain.repository.ThemeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject

data class PromptEditorUiState(
    val isNew: Boolean = true,
    val isLoading: Boolean = true,
    val mediaPrompt: String = "",
    val captionPrompt: String = "",
    val imageUrl: String = "",
    val mediaType: MediaType = MediaType.IMAGE,
    val themeTag: String? = null,
    val hashtagsText: String = "",
    val scheduledAt: Instant = Instant.now().plus(1, ChronoUnit.HOURS),
    val requiresApproval: Boolean? = null,
    val availableThemes: List<ContentTheme> = emptyList(),
    val errorMessage: String? = null,
    val isSaved: Boolean = false,
) {
    val canSave: Boolean get() = mediaPrompt.isNotBlank()
}

@HiltViewModel
class PromptEditorViewModel @Inject constructor(
    private val prompts: PromptRepository,
    private val themes: ThemeRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PromptEditorUiState())
    val uiState: StateFlow<PromptEditorUiState> = _uiState.asStateFlow()

    /** Retained so saving preserves status, attempt count and creation time. */
    private var existing: PromptItem? = null

    fun load(promptId: String?) {
        viewModelScope.launch {
            val themeList = themes.observeAll().first()
            val item = promptId?.let { prompts.getById(it) }
            existing = item

            _uiState.update {
                if (item == null) {
                    it.copy(isNew = true, isLoading = false, availableThemes = themeList)
                } else {
                    it.copy(
                        isNew = false,
                        isLoading = false,
                        mediaPrompt = item.mediaPrompt,
                        captionPrompt = item.captionPrompt.orEmpty(),
                        imageUrl = item.imageUrl.orEmpty(),
                        mediaType = item.mediaType,
                        themeTag = item.themeTag,
                        hashtagsText = item.hashtags.joinToString(" "),
                        scheduledAt = item.scheduledAt,
                        requiresApproval = item.requiresApproval,
                        availableThemes = themeList,
                    )
                }
            }
        }
    }

    fun onMediaPromptChanged(value: String) = _uiState.update { it.copy(mediaPrompt = value) }

    fun onCaptionPromptChanged(value: String) = _uiState.update { it.copy(captionPrompt = value) }

    fun onImageUrlChanged(value: String) = _uiState.update { it.copy(imageUrl = value) }

    fun onMediaTypeChanged(value: MediaType) = _uiState.update { it.copy(mediaType = value) }

    fun onThemeChanged(value: String?) = _uiState.update { it.copy(themeTag = value) }

    fun onHashtagsChanged(value: String) = _uiState.update { it.copy(hashtagsText = value) }

    fun onScheduledAtChanged(value: Instant) = _uiState.update { it.copy(scheduledAt = value) }

    fun onApprovalOverrideChanged(value: Boolean?) =
        _uiState.update { it.copy(requiresApproval = value) }

    fun save() {
        val state = _uiState.value
        if (!state.canSave) {
            _uiState.update { it.copy(errorMessage = "Add the prompt text first.") }
            return
        }

        viewModelScope.launch {
            val now = Instant.now()
            val item = PromptItem(
                id = existing?.id ?: UUID.randomUUID().toString(),
                mediaPrompt = state.mediaPrompt.trim(),
                captionPrompt = state.captionPrompt.trim().takeIf { it.isNotBlank() },
                imageUrl = state.imageUrl.trim().takeIf { it.isNotBlank() },
                mediaType = state.mediaType,
                themeTag = state.themeTag,
                hashtags = state.hashtagsText
                    .split(" ", ",", "\n")
                    .map { it.trim() }
                    .filter { it.isNotBlank() },
                scheduledAt = state.scheduledAt,
                // Editing a failed item is an implicit "try this again", so the
                // status and attempt counter reset rather than keeping it dead.
                status = existing?.status?.takeIf { it != com.autosphere.app.domain.model.PromptStatus.FAILED }
                    ?: com.autosphere.app.domain.model.PromptStatus.PENDING,
                requiresApproval = state.requiresApproval,
                sourceQueueName = existing?.sourceQueueName,
                attemptCount = 0,
                lastError = null,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )

            when (val result = prompts.upsert(item)) {
                is AppResult.Failure -> _uiState.update {
                    it.copy(errorMessage = result.error.userMessage)
                }

                is AppResult.Success -> _uiState.update { it.copy(isSaved = true) }
            }
        }
    }

    fun consumeError() = _uiState.update { it.copy(errorMessage = null) }
}
