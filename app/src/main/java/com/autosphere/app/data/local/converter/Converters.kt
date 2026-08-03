package com.autosphere.app.data.local.converter

import androidx.room.TypeConverter
import com.autosphere.app.domain.model.MediaType
import com.autosphere.app.domain.model.PostOutcome
import com.autosphere.app.domain.model.PostTarget
import com.autosphere.app.domain.model.PromptStatus
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Room type converters.
 *
 * Declared as a plain class (Room instantiates it with a no-arg constructor);
 * the actual encoding lives in the companion so mappers can reuse it without
 * constructing a converter.
 *
 * Enums are stored by **name**, not ordinal. Ordinals would silently corrupt
 * every existing row the moment someone reorders an enum constant; names fail
 * loudly instead — and here, degrade to a safe default rather than crashing a
 * background Worker.
 *
 * Timestamps are epoch millis rather than ISO strings so that range queries
 * ("scheduled before now") are integer comparisons the index can actually use.
 */
class Converters {

    @TypeConverter
    fun stringListToJson(value: List<String>): String = encodeStringList(value)

    @TypeConverter
    fun jsonToStringList(value: String): List<String> = decodeStringList(value)

    @TypeConverter
    fun mediaTypeToString(value: MediaType): String = value.name

    @TypeConverter
    fun stringToMediaType(value: String): MediaType =
        runCatching { MediaType.valueOf(value) }.getOrDefault(MediaType.IMAGE)

    @TypeConverter
    fun promptStatusToString(value: PromptStatus): String = value.name

    @TypeConverter
    fun stringToPromptStatus(value: String): PromptStatus =
        runCatching { PromptStatus.valueOf(value) }.getOrDefault(PromptStatus.PENDING)

    @TypeConverter
    fun postTargetToString(value: PostTarget): String = value.name

    @TypeConverter
    fun stringToPostTarget(value: String): PostTarget =
        runCatching { PostTarget.valueOf(value) }.getOrDefault(PostTarget.INSTAGRAM)

    @TypeConverter
    fun postOutcomeToString(value: PostOutcome): String = value.name

    @TypeConverter
    fun stringToPostOutcome(value: String): PostOutcome =
        runCatching { PostOutcome.valueOf(value) }.getOrDefault(PostOutcome.FAILED)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val stringListSerializer = ListSerializer(String.serializer())

        fun encodeStringList(value: List<String>): String =
            json.encodeToString(stringListSerializer, value)

        fun decodeStringList(value: String): List<String> =
            if (value.isBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString(stringListSerializer, value) }
                    .getOrDefault(emptyList())
            }
    }
}
