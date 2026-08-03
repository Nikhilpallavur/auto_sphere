package com.autosphere.app.data.importer

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Wire format for an imported prompt queue.
 *
 * ```json
 * {
 *   "version": 1,
 *   "queueName": "Weekly Anime Drops",
 *   "defaultThemeTag": "anime",
 *   "defaultMediaType": "IMAGE",
 *   "spacingHours": 12,
 *   "prompts": [
 *     {
 *       "id": "anime-001",
 *       "mediaPrompt": "A neon-lit Tokyo alley at night, rain-slicked pavement",
 *       "captionPrompt": "Write two punchy lines about late-night city energy",
 *       "mediaType": "IMAGE",
 *       "themeTag": "anime",
 *       "hashtags": ["#anime", "#tokyo"],
 *       "scheduledAt": "2026-08-01T18:30:00Z",
 *       "requiresApproval": false
 *     }
 *   ]
 * }
 * ```
 *
 * Design notes:
 * - Every field except `mediaPrompt` is optional. A file that is just
 *   `{"prompts":[{"mediaPrompt":"..."}]}` is valid, and items without a
 *   `scheduledAt` are auto-spaced by `spacingHours` starting from import time.
 *   Hand-writing 1,000 timestamps is not something we should ask of anyone.
 * - `id` is optional but honoured when present, which makes re-importing an
 *   edited file an *update* rather than a duplicate.
 * - A bare JSON array of prompt objects is also accepted; see [PromptQueueParser].
 */
@Serializable
data class PromptQueueDto(
    val version: Int = 1,
    val queueName: String? = null,
    val defaultThemeTag: String? = null,
    val defaultMediaType: String? = null,

    /** Hours between auto-assigned schedules when an item omits `scheduledAt`. */
    val spacingHours: Long = 24,

    /** Applied to every item that does not set its own value. */
    val requiresApproval: Boolean? = null,

    val prompts: List<PromptDto> = emptyList(),
)

@Serializable
data class PromptDto(
    val id: String? = null,

    /** The image/video instruction. The one genuinely required field. */
    @SerialName("mediaPrompt")
    val mediaPrompt: String? = null,

    /** Accepted as an alias so simpler hand-written files work unchanged. */
    @SerialName("prompt")
    val promptAlias: String? = null,

    @SerialName("text")
    val textAlias: String? = null,

    val captionPrompt: String? = null,

    /**
     * A ready-made public HTTPS image to post instead of generating one.
     * Lets a caption-only provider still produce Instagram posts.
     */
    val imageUrl: String? = null,

    /** `TEXT_ONLY`, `IMAGE` or `VIDEO`. Case-insensitive. */
    val mediaType: String? = null,

    val themeTag: String? = null,

    val hashtags: List<String> = emptyList(),

    /** ISO-8601. Either an instant (`...Z`) or a local date-time. */
    val scheduledAt: String? = null,

    val requiresApproval: Boolean? = null,
) {
    /** Resolves the prompt text across all three accepted key names. */
    val resolvedMediaPrompt: String?
        get() = listOfNotNull(mediaPrompt, promptAlias, textAlias)
            .firstOrNull { it.isNotBlank() }
}
