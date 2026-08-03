package com.autosphere.app.data.repository

import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.IoDispatcher
import com.autosphere.app.core.common.safeCall
import com.autosphere.app.data.local.asset.ThemeAssetSource
import com.autosphere.app.data.local.dao.PromptDao
import com.autosphere.app.data.local.dao.ThemeDao
import com.autosphere.app.data.mapper.toDomain
import com.autosphere.app.data.mapper.toEntity
import com.autosphere.app.domain.model.ContentTheme
import com.autosphere.app.domain.model.MediaType
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.repository.ThemeRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ThemeRepositoryImpl @Inject constructor(
    private val dao: ThemeDao,
    private val promptDao: PromptDao,
    private val assetSource: ThemeAssetSource,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ThemeRepository {

    override fun observeAll(): Flow<List<ContentTheme>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }.flowOn(io)

    override suspend fun getById(id: String): ContentTheme? = dao.getById(id)?.toDomain()

    override suspend fun upsert(theme: ContentTheme): AppResult<Unit> =
        safeCall("upsert theme") { dao.upsert(theme.toEntity()) }

    override suspend fun delete(id: String): AppResult<Unit> =
        safeCall("delete theme") { dao.deleteUserTheme(id) }

    /**
     * Upserts the bundled themes. Upsert rather than insert-if-absent so that a
     * later app update can improve a built-in theme's style guidance and users
     * pick it up; user-created themes have different ids and are never touched.
     */
    override suspend fun seedBuiltInThemes(): AppResult<Unit> = safeCall("seed themes") {
        val themes = assetSource.loadThemes().map { asset ->
            ContentTheme(
                id = asset.id,
                name = asset.name,
                description = asset.description,
                styleSuffix = asset.styleSuffix,
                captionTone = asset.captionTone,
                defaultHashtags = asset.defaultHashtags,
                isBuiltIn = true,
            ).toEntity()
        }
        if (themes.isNotEmpty()) dao.upsertAll(themes)
    }

    override suspend fun buildPromptsForTheme(
        themeId: String,
        count: Int,
        spacingHours: Long,
    ): AppResult<List<PromptItem>> {
        val asset = assetSource.findTheme(themeId)
            ?: return AppResult.Failure(AppError.Validation("That theme is no longer available."))

        val pack = assetSource.loadPrompts(themeId)
        if (pack.isEmpty()) {
            return AppResult.Failure(
                AppError.Validation("\"${asset.name}\" has no starter prompts."),
            )
        }

        // Never queue a prompt this theme already has.
        //
        // The pack used to be cycled with `index % size`, which meant asking for
        // more posts than the pack held repeated it, and a second batch always
        // restarted at the first prompt — so the queue filled with visible
        // duplicates. Comparison is normalised so trivial whitespace or casing
        // differences cannot smuggle the same prompt back in.
        val alreadyQueued = promptDao.getPromptTextsForTheme(themeId)
            .mapTo(mutableSetOf()) { it.normalisedForCompare() }

        // Pack order is curated-first, so taking from the front hands out the
        // hand-written prompts before the combinatorial long tail.
        val available = pack.filterNot { it.normalisedForCompare() in alreadyQueued }

        if (available.isEmpty()) {
            return AppResult.Failure(
                AppError.Validation(
                    "Every \"${asset.name}\" prompt is already in your queue. Publish or " +
                        "delete some to free them up.",
                ),
            )
        }

        val now = Instant.now()

        // Continue the existing schedule rather than restarting at "now".
        // Starting from zero each time stacked a new batch on top of one already
        // queued, so two posts landed in the same slot and the spacing the user
        // picked was quietly ignored.
        val lastScheduled = promptDao.getLatestScheduledAt(themeId)?.let(Instant::ofEpochMilli)
        val firstSlot = when {
            lastScheduled == null || lastScheduled.isBefore(now) -> now
            else -> lastScheduled.plusSeconds(spacingHours * 3600)
        }

        // Fewer left than asked for: seed what remains rather than failing or
        // padding with repeats. The caller reports the shortfall.
        val items = available.take(count).mapIndexed { index, basePrompt ->
            PromptItem(
                id = UUID.randomUUID().toString(),
                mediaPrompt = basePrompt,
                captionPrompt = null,
                mediaType = MediaType.IMAGE,
                themeTag = asset.id,
                hashtags = asset.defaultHashtags,
                scheduledAt = firstSlot.plusSeconds(index * spacingHours * 3600),
                sourceQueueName = asset.name,
                createdAt = now,
                updatedAt = now,
            )
        }
        return AppResult.Success(items)
    }
}

/**
 * Comparison key for "is this prompt already queued?".
 *
 * Case- and whitespace-insensitive so a prompt that differs only cosmetically —
 * from an edit, or a re-run of the pack generator — still counts as the same
 * prompt rather than reappearing as a near-identical duplicate.
 */
private fun String.normalisedForCompare(): String = trim().lowercase().replace(WHITESPACE, " ")

private val WHITESPACE = Regex("\\s+")
