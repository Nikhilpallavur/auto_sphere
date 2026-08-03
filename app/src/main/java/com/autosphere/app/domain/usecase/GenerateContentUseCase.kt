package com.autosphere.app.domain.usecase

import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.model.GeneratedDraft
import com.autosphere.app.domain.model.MediaType
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.repository.AiProvider
import com.autosphere.app.domain.repository.DraftRepository
import com.autosphere.app.domain.repository.GeneratedMedia
import com.autosphere.app.domain.repository.MediaPrefetcher
import com.autosphere.app.domain.repository.ThemeRepository
import java.util.UUID
import javax.inject.Inject

/**
 * Turns one [PromptItem] into a saved [GeneratedDraft] using a specific
 * [AiProvider].
 *
 * The provider is a *parameter*, not an injected singleton: two accounts in the
 * same background pass may be on different providers with different keys, and
 * the only way that works is if the caller resolves the provider per account and
 * hands it in.
 *
 * Caption first, image second — captions are far cheaper, so a wrong key or an
 * exhausted quota surfaces before the user pays for an image.
 */
class GenerateContentUseCase @Inject constructor(
    private val themes: ThemeRepository,
    private val drafts: DraftRepository,
    private val mediaPrefetcher: MediaPrefetcher,
) {

    suspend operator fun invoke(
        prompt: PromptItem,
        provider: AiProvider,
        config: AutomationConfig,
    ): AppResult<GeneratedDraft> {
        // An account-level theme override wins over the prompt's own tag, which
        // is how "force everything on this account through one look" works.
        val themeTag = config.customThemeTag ?: prompt.themeTag
        val theme = themeTag?.let { themes.getById(it) }

        val captionInstruction = prompt.captionPrompt?.takeIf { it.isNotBlank() }
            ?: "Write a caption for a post about: ${prompt.mediaPrompt}"

        val caption = when (
            val result = provider.generateCaption(
                instruction = captionInstruction,
                tone = theme?.captionTone,
            )
        ) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }

        // Hashtags are appended outside the model's output so the user's chosen
        // tags are never quietly dropped or rewritten by the LLM.
        val fullCaption = buildString {
            append(caption)
            val tags = (prompt.hashtags + theme?.defaultHashtags.orEmpty()).distinct()
            if (tags.isNotEmpty()) {
                append("\n\n")
                append(tags.joinToString(" ") { if (it.startsWith("#")) it else "#$it" })
            }
        }

        val media = when (prompt.mediaType) {
            MediaType.TEXT_ONLY -> null

            MediaType.IMAGE -> {
                val supplied = prompt.imageUrl?.takeIf { it.isNotBlank() }
                if (supplied != null) {
                    // User-hosted image: no generation, and no expiry to race —
                    // unlike a provider-hosted URL, this one stays resolvable.
                    GeneratedMedia(url = supplied, expiresAt = null)
                } else {
                    if (!provider.type.supportsImages) {
                        return AppResult.Failure(
                            AppError.Validation(
                                "${provider.type.displayName} writes captions but cannot generate " +
                                    "images. Add an image URL to this prompt, switch the account to " +
                                    "OpenAI, or make it a text post.",
                            ),
                        )
                    }
                    val styled = theme?.applyToMediaPrompt(prompt.mediaPrompt) ?: prompt.mediaPrompt
                    when (val result = provider.generateImage(styled)) {
                        is AppResult.Failure -> return result
                        is AppResult.Success -> result.data
                    }
                }
            }

            MediaType.VIDEO -> return AppResult.Failure(
                AppError.Validation(
                    "Video posts aren't supported yet. Change this item to an image or text post.",
                ),
            )
        }

        val draft = GeneratedDraft(
            // Reuse the existing draft row when regenerating, so the unique index
            // on promptId is never violated.
            id = drafts.getByPromptId(prompt.id)?.id ?: UUID.randomUUID().toString(),
            promptId = prompt.id,
            caption = fullCaption,
            mediaUrl = media?.url,
            mediaExpiresAt = media?.expiresAt,
            userEdited = false,
        )

        return when (val saved = drafts.upsert(draft)) {
            is AppResult.Failure -> saved
            is AppResult.Success -> {
                // Pull the bytes down now, while the provider's signed URL is
                // still alive. A pass that runs at 3am would otherwise leave a
                // draft whose preview is already dead by the time anyone opens
                // the review screen. Fire-and-forget: publishing does not depend
                // on it, and a failed prefetch must not fail generation.
                draft.mediaUrl?.let(mediaPrefetcher::prefetch)
                AppResult.Success(draft)
            }
        }
    }
}
