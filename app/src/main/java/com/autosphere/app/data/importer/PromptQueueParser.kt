package com.autosphere.app.data.importer

import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.MediaType
import com.autosphere.app.domain.model.PromptItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Outcome of parsing an import file. */
data class ParsedQueue(
    val queueName: String?,
    val prompts: List<PromptItem>,
    /** Items that were dropped, with the reason — surfaced to the user verbatim. */
    val skipped: List<String>,
)

/**
 * Parses a user-supplied prompt queue file into domain [PromptItem]s.
 *
 * Import is deliberately **lenient**: a single malformed row out of 1,000 must
 * not reject the whole file. Bad rows are collected into [ParsedQueue.skipped]
 * and reported, and everything valid is imported. Only a file that is not JSON
 * at all, or that yields zero usable prompts, is treated as a hard failure.
 */
@Singleton
class PromptQueueParser @Inject constructor() {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parse(content: String, now: Instant = Instant.now()): AppResult<ParsedQueue> {
        if (content.isBlank()) {
            return AppResult.Failure(AppError.Validation("That file is empty."))
        }

        val dto = decode(content)
            ?: return AppResult.Failure(
                AppError.Validation(
                    "Could not read that file as JSON. Expected an object with a \"prompts\" " +
                        "array, or a plain array of prompt objects.",
                ),
            )

        if (dto.prompts.isEmpty()) {
            return AppResult.Failure(AppError.Validation("No prompts found in that file."))
        }

        val skipped = mutableListOf<String>()
        val items = mutableListOf<PromptItem>()
        var autoScheduleCursor = now

        dto.prompts.forEachIndexed { index, promptDto ->
            val text = promptDto.resolvedMediaPrompt
            if (text.isNullOrBlank()) {
                skipped += "Item ${index + 1}: no prompt text"
                return@forEachIndexed
            }

            val scheduledAt = promptDto.scheduledAt?.let { raw ->
                parseTimestamp(raw) ?: run {
                    skipped += "Item ${index + 1}: unreadable date \"$raw\", auto-scheduled instead"
                    null
                }
            } ?: autoScheduleCursor.also {
                // Only advance the cursor for items we actually auto-schedule, so
                // explicitly-dated items do not shift everything after them.
                autoScheduleCursor = autoScheduleCursor.plusSeconds(dto.spacingHours * 3600)
            }

            items += PromptItem(
                id = promptDto.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                mediaPrompt = text.trim(),
                captionPrompt = promptDto.captionPrompt?.trim()?.takeIf { it.isNotBlank() },
                imageUrl = promptDto.imageUrl?.trim()?.takeIf { it.isNotBlank() },
                mediaType = parseMediaType(promptDto.mediaType ?: dto.defaultMediaType),
                themeTag = promptDto.themeTag ?: dto.defaultThemeTag,
                hashtags = promptDto.hashtags.map { it.trim() }.filter { it.isNotBlank() },
                scheduledAt = scheduledAt,
                requiresApproval = promptDto.requiresApproval ?: dto.requiresApproval,
                sourceQueueName = dto.queueName,
                createdAt = now,
                updatedAt = now,
            )
        }

        if (items.isEmpty()) {
            return AppResult.Failure(
                AppError.Validation("None of the ${dto.prompts.size} items had usable prompt text."),
            )
        }

        return AppResult.Success(
            ParsedQueue(queueName = dto.queueName, prompts = items, skipped = skipped),
        )
    }

    /**
     * Accepts both supported top-level shapes: the full envelope object, and a
     * bare array of prompt objects (which is what people naturally write first).
     */
    private fun decode(content: String): PromptQueueDto? = runCatching {
        when (val element = json.parseToJsonElement(content.trim())) {
            is JsonArray -> PromptQueueDto(
                prompts = json.decodeFromJsonElement(
                    kotlinx.serialization.builtins.ListSerializer(PromptDto.serializer()),
                    element,
                ),
            )

            is JsonObject -> json.decodeFromJsonElement(PromptQueueDto.serializer(), element)
            else -> null
        }
    }.getOrNull()

    private fun parseMediaType(raw: String?): MediaType {
        if (raw.isNullOrBlank()) return MediaType.IMAGE
        return runCatching { MediaType.valueOf(raw.trim().uppercase()) }
            .getOrDefault(MediaType.IMAGE)
    }

    /**
     * Handles the two formats people actually write: a UTC instant
     * (`2026-08-01T18:30:00Z`) and a bare local date-time
     * (`2026-08-01T18:30:00`), the latter interpreted in the device's zone.
     */
    private fun parseTimestamp(raw: String): Instant? {
        val trimmed = raw.trim()
        return try {
            Instant.parse(trimmed)
        } catch (_: DateTimeParseException) {
            try {
                LocalDateTime.parse(trimmed).atZone(ZoneId.systemDefault()).toInstant()
            } catch (_: DateTimeParseException) {
                null
            }
        }
    }
}
