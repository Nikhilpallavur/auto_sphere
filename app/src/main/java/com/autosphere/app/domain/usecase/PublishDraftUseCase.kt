package com.autosphere.app.domain.usecase

import com.autosphere.app.core.common.AppConstants
import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.model.GeneratedDraft
import com.autosphere.app.domain.model.MediaType
import com.autosphere.app.domain.model.PostOutcome
import com.autosphere.app.domain.model.PostRecord
import com.autosphere.app.domain.model.PostTarget
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.model.PromptStatus
import com.autosphere.app.domain.model.SocialAccount
import com.autosphere.app.domain.repository.AccountRepository
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.repository.PostHistoryRepository
import com.autosphere.app.domain.repository.PromptRepository
import com.autosphere.app.domain.repository.PublishResult
import com.autosphere.app.domain.repository.PublishingRepository
import java.time.Duration
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlin.math.min

/**
 * Publishes one draft on behalf of one account, and records the outcome.
 *
 * The only route to Meta for both the background Worker and the manual
 * "Approve & post" button, so the rate limit, the audit record and the status
 * transition cannot be bypassed by taking a different path.
 */
class PublishDraftUseCase @Inject constructor(
    private val publishing: PublishingRepository,
    private val accounts: AccountRepository,
    private val configRepository: ConfigRepository,
    private val history: PostHistoryRepository,
    private val prompts: PromptRepository,
) {

    /**
     * @param account the publishing destination. When null it is resolved from
     *   the prompt's `accountId` — which is what the Drafts screen relies on,
     *   since the user may be reviewing an item from any account.
     */
    suspend operator fun invoke(
        prompt: PromptItem,
        draft: GeneratedDraft,
        account: SocialAccount? = null,
        config: AutomationConfig? = null,
    ): AppResult<PublishResult> {
        val now = Instant.now()

        val target = account
            ?: prompt.accountId?.let { accounts.getById(it) }
            ?: accounts.getActive().firstOrNull()
            ?: return fail(
                prompt,
                draft,
                AppError.Auth("Connect an account before publishing."),
            )

        if (target.isTokenExpired(now)) {
            return fail(
                prompt,
                draft,
                AppError.Auth("${target.displayHandle}: the Meta connection expired. Reconnect to keep posting."),
            )
        }

        // A provider-hosted image URL that has already lapsed cannot be fetched
        // by Instagram. Catching it here gives a clear "regenerate" message
        // instead of an opaque Graph API error.
        if (!draft.isPublishable(now)) {
            return fail(
                prompt,
                draft,
                AppError.Validation("The generated image link expired. Regenerate this post."),
            )
        }

        // This account's own credential, not a shared one — see PublishingRepository.
        val token = accounts.getAccessToken(target.id)
            ?: return fail(
                prompt,
                draft,
                AppError.Auth("${target.displayHandle} has no saved access token. Reconnect it."),
            )

        val effectiveConfig = config
            ?: configRepository.resolveFor(target.id)?.config
            ?: configRepository.getGlobalConfig()

        checkRateLimit(effectiveConfig, now)?.let { return fail(prompt, draft, it) }

        prompts.updateStatus(prompt.id, PromptStatus.PUBLISHING)

        val result = when (prompt.mediaType) {
            MediaType.IMAGE -> {
                val igUserId = target.remoteUserId?.takeIf {
                    target.platform == com.autosphere.app.domain.model.SocialPlatform.INSTAGRAM
                }
                if (igUserId.isNullOrBlank()) {
                    return fail(
                        prompt,
                        draft,
                        AppError.Validation(
                            "${target.displayHandle} has no Instagram Business account linked. " +
                                "Reconnect it, or convert the account to Business and link it to a Page.",
                        ),
                    )
                }
                val imageUrl = draft.mediaUrl
                if (imageUrl.isNullOrBlank()) {
                    return fail(prompt, draft, AppError.Validation("This draft has no image."))
                }
                publishing.publishInstagramImage(token, igUserId, imageUrl, draft.caption)
            }

            MediaType.TEXT_ONLY -> {
                val pageId = target.pageId
                if (pageId.isNullOrBlank()) {
                    return fail(
                        prompt,
                        draft,
                        AppError.Validation("${target.displayHandle} has no Facebook Page to post text to."),
                    )
                }
                publishing.publishFacebookText(token, pageId, draft.caption)
            }

            MediaType.VIDEO -> return fail(
                prompt,
                draft,
                AppError.Validation("Video posts aren't supported yet."),
            )
        }

        return when (result) {
            is AppResult.Failure -> fail(prompt, draft, result.error)

            is AppResult.Success -> {
                history.record(
                    PostRecord(
                        id = UUID.randomUUID().toString(),
                        promptId = prompt.id,
                        target = prompt.mediaType.toTarget(),
                        outcome = PostOutcome.PUBLISHED,
                        captionSnapshot = draft.caption,
                        mediaUrlSnapshot = draft.mediaUrl,
                        remotePostId = result.data.remotePostId,
                        permalink = result.data.permalink,
                        attemptedAt = now,
                    ),
                )
                prompts.updateStatus(prompt.id, PromptStatus.PUBLISHED)
                result
            }
        }
    }

    /**
     * Enforces the smaller of the account's daily cap and Instagram's hard limit
     * of 50 published posts per rolling 24 hours. Crossing Meta's limit gets
     * containers rejected outright, so we stop short of it ourselves.
     */
    private suspend fun checkRateLimit(config: AutomationConfig, now: Instant): AppError? {
        val cap = min(config.dailyPostLimit, AppConstants.INSTAGRAM_DAILY_PUBLISH_LIMIT)
        val published = history.countPublishedSince(now.minus(Duration.ofHours(24)))

        return if (published >= cap) {
            AppError.RateLimited(
                userMessage = "Daily limit reached ($published of $cap in the last 24 hours).",
            )
        } else {
            null
        }
    }

    /** Records the failure, moves the prompt to a sane state, and returns it. */
    private suspend fun fail(
        prompt: PromptItem,
        draft: GeneratedDraft,
        error: AppError,
    ): AppResult<PublishResult> {
        history.record(
            PostRecord(
                id = UUID.randomUUID().toString(),
                promptId = prompt.id,
                target = prompt.mediaType.toTarget(),
                outcome = PostOutcome.FAILED,
                captionSnapshot = draft.caption,
                mediaUrlSnapshot = draft.mediaUrl,
                errorMessage = error.userMessage,
            ),
        )

        prompts.incrementAttempt(prompt.id)

        // Rate limiting is not the item's fault — leave it pending so it goes out
        // on the next pass. Everything else retries or gives up based on how many
        // attempts it has already had.
        val nextStatus = when {
            error is AppError.RateLimited -> PromptStatus.PENDING
            prompt.canRetry -> PromptStatus.PENDING
            else -> PromptStatus.FAILED
        }
        prompts.updateStatus(prompt.id, nextStatus, error.userMessage)

        return AppResult.Failure(error)
    }

    private fun MediaType.toTarget(): PostTarget =
        if (this == MediaType.TEXT_ONLY) PostTarget.FACEBOOK_PAGE else PostTarget.INSTAGRAM
}
