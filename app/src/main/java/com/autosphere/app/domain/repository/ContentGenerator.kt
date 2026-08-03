package com.autosphere.app.domain.repository

import com.autosphere.app.core.common.AppResult
import java.time.Instant

/**
 * Result of an image generation call.
 *
 * @property url public HTTPS URL of the generated image. This is handed
 *   straight to Instagram, which fetches it server-side.
 * @property expiresAt when [url] stops resolving. Provider-hosted URLs are
 *   short-lived; see [com.autosphere.app.domain.model.GeneratedDraft].
 */
data class GeneratedMedia(
    val url: String,
    val expiresAt: Instant?,
)

/**
 * AI content generation, provider-agnostic.
 *
 * Implementations read the user's API key from [CredentialsRepository] on each
 * call rather than caching it, so revoking a key in Settings takes effect on the
 * very next generation instead of after a process restart.
 */
interface ContentGenerator {

    /**
     * Writes a caption.
     *
     * @param instruction what the caption should say.
     * @param tone theme voice guidance, prepended to the instruction.
     * @param maxCharacters Instagram truncates captions at 2,200 characters.
     */
    suspend fun generateCaption(
        instruction: String,
        tone: String? = null,
        maxCharacters: Int = 2_200,
    ): AppResult<String>

    /** Generates an image and returns its provider-hosted URL. */
    suspend fun generateImage(prompt: String): AppResult<GeneratedMedia>

    /** Cheap round-trip used by Settings to validate a pasted API key. */
    suspend fun validateApiKey(): AppResult<Unit>
}
