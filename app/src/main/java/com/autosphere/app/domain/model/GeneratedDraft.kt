package com.autosphere.app.domain.model

import java.time.Instant

/**
 * AI output for one [PromptItem], before it is published.
 *
 * ### Why [mediaExpiresAt] exists
 * Instagram's Content Publishing API cannot accept image bytes — it fetches the
 * image from a public HTTPS URL that *we* supply. With no backend, that URL is
 * whatever the AI provider handed back, and those are short-lived (OpenAI ~60
 * minutes, Replicate ~1 hour). So a draft is only publishable inside that
 * window; past it, the media must be regenerated. The queue processor checks
 * this before every publish attempt rather than discovering it as a Graph API
 * error.
 *
 * @property userEdited set once the user changes the caption by hand, so a
 *   regeneration pass knows not to silently overwrite their words.
 */
data class GeneratedDraft(
    val id: String,
    val promptId: String,
    val caption: String,
    val mediaUrl: String? = null,
    val mediaExpiresAt: Instant? = null,
    val userEdited: Boolean = false,
    val createdAt: Instant = Instant.now(),
) {
    /**
     * True when this draft can still be handed to the Graph API.
     * Text-only drafts never expire; media drafts expire with their URL.
     */
    fun isPublishable(now: Instant): Boolean = when {
        mediaUrl == null -> caption.isNotBlank()
        mediaExpiresAt == null -> true
        else -> now.isBefore(mediaExpiresAt)
    }
}
