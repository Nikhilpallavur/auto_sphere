package com.autosphere.app.data.mapper

import com.autosphere.app.data.local.converter.Converters
import com.autosphere.app.data.local.entity.DraftEntity
import com.autosphere.app.data.local.entity.PostRecordEntity
import com.autosphere.app.data.local.entity.PromptEntity
import com.autosphere.app.data.local.entity.ThemeEntity
import com.autosphere.app.domain.model.ContentTheme
import com.autosphere.app.domain.model.GeneratedDraft
import com.autosphere.app.domain.model.PostRecord
import com.autosphere.app.domain.model.PromptItem
import java.time.Instant

/**
 * Entity <-> domain mapping.
 *
 * Keeping these separate from both layers means the storage schema can change
 * (add a column, rename a field) without the domain model — and therefore every
 * ViewModel and use case — moving at all.
 */

// ---- Prompt ---------------------------------------------------------------

fun PromptEntity.toDomain(): PromptItem = PromptItem(
    id = id,
    accountId = accountId,
    mediaPrompt = mediaPrompt,
    captionPrompt = captionPrompt,
    imageUrl = imageUrl,
    mediaType = mediaType,
    themeTag = themeTag,
    hashtags = Converters.decodeStringList(hashtags),
    scheduledAt = Instant.ofEpochMilli(scheduledAt),
    status = status,
    requiresApproval = requiresApproval,
    sourceQueueName = sourceQueueName,
    attemptCount = attemptCount,
    lastError = lastError,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

fun PromptItem.toEntity(): PromptEntity = PromptEntity(
    id = id,
    accountId = accountId,
    mediaPrompt = mediaPrompt,
    captionPrompt = captionPrompt,
    imageUrl = imageUrl,
    mediaType = mediaType,
    themeTag = themeTag,
    hashtags = Converters.encodeStringList(hashtags),
    scheduledAt = scheduledAt.toEpochMilli(),
    status = status,
    requiresApproval = requiresApproval,
    sourceQueueName = sourceQueueName,
    attemptCount = attemptCount,
    lastError = lastError,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

// ---- Draft ----------------------------------------------------------------

fun DraftEntity.toDomain(): GeneratedDraft = GeneratedDraft(
    id = id,
    promptId = promptId,
    caption = caption,
    mediaUrl = mediaUrl,
    mediaExpiresAt = mediaExpiresAt?.let(Instant::ofEpochMilli),
    userEdited = userEdited,
    createdAt = Instant.ofEpochMilli(createdAt),
)

fun GeneratedDraft.toEntity(): DraftEntity = DraftEntity(
    id = id,
    promptId = promptId,
    caption = caption,
    mediaUrl = mediaUrl,
    mediaExpiresAt = mediaExpiresAt?.toEpochMilli(),
    userEdited = userEdited,
    createdAt = createdAt.toEpochMilli(),
)

// ---- Post history ---------------------------------------------------------

fun PostRecordEntity.toDomain(): PostRecord = PostRecord(
    id = id,
    promptId = promptId,
    target = target,
    outcome = outcome,
    captionSnapshot = captionSnapshot,
    mediaUrlSnapshot = mediaUrlSnapshot,
    remotePostId = remotePostId,
    permalink = permalink,
    errorMessage = errorMessage,
    attemptedAt = Instant.ofEpochMilli(attemptedAt),
)

fun PostRecord.toEntity(): PostRecordEntity = PostRecordEntity(
    id = id,
    promptId = promptId,
    target = target,
    outcome = outcome,
    captionSnapshot = captionSnapshot,
    mediaUrlSnapshot = mediaUrlSnapshot,
    remotePostId = remotePostId,
    permalink = permalink,
    errorMessage = errorMessage,
    attemptedAt = attemptedAt.toEpochMilli(),
)

// ---- Theme ----------------------------------------------------------------

fun ThemeEntity.toDomain(): ContentTheme = ContentTheme(
    id = id,
    name = name,
    description = description,
    styleSuffix = styleSuffix,
    captionTone = captionTone,
    defaultHashtags = Converters.decodeStringList(defaultHashtags),
    isBuiltIn = isBuiltIn,
)

fun ContentTheme.toEntity(): ThemeEntity = ThemeEntity(
    id = id,
    name = name,
    description = description,
    styleSuffix = styleSuffix,
    captionTone = captionTone,
    defaultHashtags = Converters.encodeStringList(defaultHashtags),
    isBuiltIn = isBuiltIn,
)
