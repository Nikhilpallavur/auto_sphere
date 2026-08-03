package com.autosphere.app.domain.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.GeneratedDraft
import kotlinx.coroutines.flow.Flow

/** Generated-but-unpublished content. */
interface DraftRepository {

    /** Drafts awaiting review, newest first. */
    fun observeAll(): Flow<List<GeneratedDraft>>

    fun observeById(id: String): Flow<GeneratedDraft?>

    suspend fun getById(id: String): GeneratedDraft?

    suspend fun getByPromptId(promptId: String): GeneratedDraft?

    suspend fun upsert(draft: GeneratedDraft): AppResult<Unit>

    /** Marks the caption as hand-edited so regeneration will not clobber it. */
    suspend fun updateCaption(id: String, caption: String): AppResult<Unit>

    suspend fun delete(id: String): AppResult<Unit>
}
