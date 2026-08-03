package com.autosphere.app.domain.model

import java.time.Instant

/**
 * What kind of post a prompt should produce.
 *
 * Instagram treats each of these as a different container type, so the media
 * type decides both which AI call we make and which Graph API payload we build.
 */
enum class MediaType {
    /** Caption only — Facebook Page text post. Instagram does not allow this. */
    TEXT_ONLY,

    /** Single generated image + caption. The default for most themes. */
    IMAGE,

    /** Short-form video / Reel. Requires a hosted MP4. */
    VIDEO,
}

/**
 * Lifecycle of a single queue item.
 *
 * The queue processor only ever picks up [PENDING] items whose schedule is due,
 * which makes the whole pipeline idempotent: a Worker that is killed mid-run
 * leaves the item in an intermediate state, and the recovery pass resets it.
 */
enum class PromptStatus {
    /** Waiting for its scheduled time. */
    PENDING,

    /** AI generation in flight. */
    GENERATING,

    /** Content generated; user must approve before it goes out. */
    AWAITING_APPROVAL,

    /** Approved/auto-approved; publishing to Meta in flight. */
    PUBLISHING,

    /** Successfully published — see the matching PostRecord. */
    PUBLISHED,

    /** Generation or publishing failed permanently. Holds [PromptItem.lastError]. */
    FAILED,

    /** User skipped this item; never retried. */
    SKIPPED,
}

/**
 * One unit of work in the automation queue.
 *
 * A prompt is the *instruction*, not the content. Generated captions and media
 * live on [GeneratedDraft], keyed by prompt id, so regenerating never destroys
 * the original instruction.
 *
 * @property mediaPrompt text handed to the image/video model.
 * @property captionPrompt text handed to the caption model. When null, the
 *   caption is derived from [mediaPrompt] plus the theme's style guidance.
 * @property scheduledAt when this should publish. Items in the past are picked
 *   up on the next queue pass (a phone that was offline all day still catches
 *   up rather than silently skipping).
 * @property requiresApproval per-item override of the global automation setting.
 * @property attemptCount incremented on each failed run; the processor gives up
 *   after [MAX_ATTEMPTS] to avoid burning API credits on a poisoned item.
 */
data class PromptItem(
    val id: String,
    /** Owning account, or null for a global item any account may claim. */
    val accountId: String? = null,
    val mediaPrompt: String,
    val captionPrompt: String? = null,

    /**
     * A ready-made image to post, instead of generating one.
     *
     * Must be a publicly reachable HTTPS URL — Instagram fetches it server-side.
     * When set, image generation is skipped entirely, which is what lets a
     * caption-only provider (Gemini, Kimi, Ollama) still produce Instagram posts.
     * It also has no expiry, unlike a provider-hosted generated image.
     */
    val imageUrl: String? = null,

    val mediaType: MediaType = MediaType.IMAGE,
    val themeTag: String? = null,
    val hashtags: List<String> = emptyList(),
    val scheduledAt: Instant,
    val status: PromptStatus = PromptStatus.PENDING,
    val requiresApproval: Boolean? = null,
    val sourceQueueName: String? = null,
    val attemptCount: Int = 0,
    val lastError: String? = null,
    val createdAt: Instant = Instant.now(),
    val updatedAt: Instant = Instant.now(),
) {
    /** True when this item is eligible for processing at [now]. */
    fun isDue(now: Instant): Boolean =
        status == PromptStatus.PENDING && !scheduledAt.isAfter(now)

    /** False once we have retried too many times. */
    val canRetry: Boolean get() = attemptCount < MAX_ATTEMPTS

    companion object {
        const val MAX_ATTEMPTS = 3
    }
}
