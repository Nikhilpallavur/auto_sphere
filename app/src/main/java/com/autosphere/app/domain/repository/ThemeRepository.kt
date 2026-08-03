package com.autosphere.app.domain.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.ContentTheme
import com.autosphere.app.domain.model.PromptItem
import kotlinx.coroutines.flow.Flow

/** Built-in and user-created content themes. */
interface ThemeRepository {

    fun observeAll(): Flow<List<ContentTheme>>

    suspend fun getById(id: String): ContentTheme?

    suspend fun upsert(theme: ContentTheme): AppResult<Unit>

    suspend fun delete(id: String): AppResult<Unit>

    /**
     * Populates the built-in themes on first launch. Idempotent — safe to call
     * on every cold start.
     */
    suspend fun seedBuiltInThemes(): AppResult<Unit>

    /**
     * Reads the bundled prompt pack for [themeId] and returns queue items
     * scheduled from now at [spacingHours] intervals. The caller decides whether
     * to persist them, so the user can preview before committing.
     */
    suspend fun buildPromptsForTheme(
        themeId: String,
        count: Int,
        spacingHours: Long,
    ): AppResult<List<PromptItem>>
}
