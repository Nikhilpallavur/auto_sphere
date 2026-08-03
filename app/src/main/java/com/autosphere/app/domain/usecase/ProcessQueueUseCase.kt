package com.autosphere.app.domain.usecase

import android.util.Log
import com.autosphere.app.background.notification.AutoSphereNotifier
import com.autosphere.app.core.common.AppConstants
import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.data.repository.AiProviderResolver
import com.autosphere.app.domain.model.PromptStatus
import com.autosphere.app.domain.model.ResolvedAccountConfig
import com.autosphere.app.domain.model.SocialAccount
import com.autosphere.app.domain.repository.AccountRepository
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.repository.PostHistoryRepository
import com.autosphere.app.domain.repository.PromptRepository
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.min

/** What one queue pass accomplished, aggregated across every account. */
data class QueuePassSummary(
    val accountsProcessed: Int = 0,
    val considered: Int = 0,
    val generated: Int = 0,
    val published: Int = 0,
    val awaitingApproval: Int = 0,
    val failed: Int = 0,
    val shouldRetry: Boolean = false,
    /**
     * Why a pass produced nothing, in the user's terms.
     *
     * A pass that does nothing is the normal case — outside the window, nothing
     * due, cap reached — but it is indistinguishable from a broken one unless
     * the reason survives to the UI. Collecting them here is what lets "Run now"
     * say *why* it did nothing instead of silently finishing.
     */
    val skipReasons: List<String> = emptyList(),
) {
    /** True when the pass actually moved something through the pipeline. */
    val didWork: Boolean
        get() = generated > 0 || published > 0 || awaitingApproval > 0 || failed > 0

    /** One line fit to show the user after a manual run. */
    fun describe(): String = when {
        didWork -> buildList {
            if (published > 0) add("published $published")
            if (awaitingApproval > 0) add("$awaitingApproval awaiting approval")
            if (generated > 0 && published == 0 && awaitingApproval == 0) add("generated $generated")
            if (failed > 0) add("$failed failed")
        }.joinToString(", ").replaceFirstChar { it.uppercase() } + "."

        skipReasons.isNotEmpty() -> skipReasons.distinct().joinToString(" ")

        else -> "Nothing to do right now."
    }
}

/**
 * One pass of the automation pipeline, across **every active account**.
 *
 * Per account the sequence is:
 *  1. Resolve its configuration — its own override, or the global default.
 *  2. Skip it unless the clock is inside that config's posting window.
 *  3. Build the AI provider from the resolved config and its decrypted key.
 *  4. Generate, then publish or park for approval, one item at a time.
 *
 * Accounts are processed **sequentially**, and so are the items inside each.
 * Running them concurrently would blow through per-provider rate limits and make
 * the daily post cap racy — two parallel passes can both read "4 of 5 used" and
 * both publish.
 */
class ProcessQueueUseCase @Inject constructor(
    private val prompts: PromptRepository,
    private val accounts: AccountRepository,
    private val configRepository: ConfigRepository,
    private val history: PostHistoryRepository,
    private val providerResolver: AiProviderResolver,
    private val generateContent: GenerateContentUseCase,
    private val publishDraft: PublishDraftUseCase,
    private val notifier: AutoSphereNotifier,
) {

    /**
     * @param manual true when the user pressed "Run now" rather than WorkManager
     *        firing the periodic pass. A manual run ignores each account's
     *        posting window — the user asking for a pass *is* the schedule — but
     *        every other guard still applies. See [processAccount].
     */
    suspend operator fun invoke(
        now: Instant = Instant.now(),
        manual: Boolean = false,
    ): QueuePassSummary {
        // Recover rows a previously-killed Worker abandoned mid-flight before
        // deciding what is due.
        prompts.recoverStaleInFlight()

        val resolved = configRepository.resolveForAllActive()
        if (resolved.isEmpty()) {
            return QueuePassSummary(
                skipReasons = listOf("No connected accounts. Connect one to start automating."),
            )
        }

        var summary = QueuePassSummary()

        for (entry in resolved) {
            summary = summary.merge(processAccount(entry, now, manual))
        }

        return summary.copy(accountsProcessed = resolved.size)
    }

    private suspend fun processAccount(
        entry: ResolvedAccountConfig,
        now: Instant,
        manual: Boolean,
    ): QueuePassSummary {
        val account = entry.account
        val config = entry.config

        if (account.isTokenExpired(now)) {
            val message =
                "${account.displayHandle}: the Meta connection expired. Reconnect to resume."
            notifier.notifyFailure(promptId = "token-${account.id}", message = message)
            return QueuePassSummary(skipReasons = listOf(message))
        }

        // Warn before it lapses — with no backend there is nothing to refresh the
        // token for the user, so silence here means automation just stops dead.
        account.tokenExpiresAt?.let { expiry ->
            if (expiry.isBefore(now.plus(SocialAccountRenewalWindow))) {
                notifier.notifyTokenExpiring(
                    Duration.between(now, expiry).toDays().coerceAtLeast(0),
                )
            }
        }

        // Outside the posting window this account does nothing at all — no
        // generation either, so we never pay for content that cannot go out.
        //
        // A manual run skips this check on purpose: the button exists precisely
        // to publish outside the schedule, and gating it on the window made
        // "Run now" a silent no-op for most of the day. The two guards below
        // still apply to manual runs — they protect against Meta's hard publish
        // limit and against publishing work that does not exist, neither of
        // which the user is overriding by pressing a button.
        val localTime = LocalTime.now(ZoneId.systemDefault())
        if (!manual && !config.postingWindow.contains(localTime)) {
            Log.i(TAG, "${account.displayHandle}: outside posting window ${config.postingWindow.format()}")
            return QueuePassSummary(
                skipReasons = listOf(
                    "${account.displayHandle}: outside the posting window " +
                        "(${config.postingWindow.format()}).",
                ),
            )
        }

        val budget = remainingPostBudget(config.dailyPostLimit, now)
        if (budget <= 0) {
            return QueuePassSummary(
                skipReasons = listOf(
                    "${account.displayHandle}: daily post limit of " +
                        "${config.dailyPostLimit} already reached.",
                ),
            )
        }

        val due = prompts.getDuePromptsForAccount(account.id, now, budget)
        if (due.isEmpty()) {
            return QueuePassSummary(
                skipReasons = listOf("${account.displayHandle}: nothing in the queue is due yet."),
            )
        }

        // One provider instance for the whole account, built from its resolved
        // config and its own decrypted key.
        val provider = providerResolver.forConfig(config)

        var generated = 0
        var published = 0
        var awaiting = 0
        var failed = 0
        var retryable = false

        for (prompt in due) {
            prompts.updateStatus(prompt.id, PromptStatus.GENERATING)

            val draft = when (val result = generateContent(prompt, provider, config)) {
                is AppResult.Success -> {
                    generated++
                    result.data
                }

                is AppResult.Failure -> {
                    failed++
                    retryable = retryable || result.error.isTransient()
                    handleFailure(prompt.id, prompt.canRetry, result.error)
                    continue
                }
            }

            // Per-item override beats the account's auto-post setting.
            val needsApproval = prompt.requiresApproval ?: !config.autoPostEnabled
            if (needsApproval) {
                prompts.updateStatus(prompt.id, PromptStatus.AWAITING_APPROVAL)
                notifier.notifyApprovalRequired(prompt.id, draft.caption)
                awaiting++
                continue
            }

            when (val result = publishDraft(prompt, draft, account, config)) {
                is AppResult.Success -> {
                    published++
                    notifier.notifyPublished(prompt.id, draft.caption, result.data.permalink)
                }

                is AppResult.Failure -> {
                    failed++
                    retryable = retryable || result.error.isTransient()
                    // PublishDraftUseCase already wrote history and set status;
                    // only the user-facing alert is left.
                    notifier.notifyFailure(prompt.id, result.error.userMessage)
                }
            }
        }

        return QueuePassSummary(
            considered = due.size,
            generated = generated,
            published = published,
            awaitingApproval = awaiting,
            failed = failed,
            shouldRetry = retryable,
        )
    }

    private suspend fun handleFailure(promptId: String, canRetry: Boolean, error: AppError) {
        prompts.incrementAttempt(promptId)
        prompts.updateStatus(
            promptId,
            if (canRetry && error.isTransient()) PromptStatus.PENDING else PromptStatus.FAILED,
            error.userMessage,
        )
        // Only surface permanent failures. Notifying on every transient blip
        // trains the user to ignore the channel that actually matters.
        if (!error.isTransient()) {
            notifier.notifyFailure(promptId, error.userMessage)
        }
    }

    /**
     * Publishing budget left in the rolling 24 hours, bounded by Instagram's hard
     * limit of 50 as well as the user's own cap.
     *
     * Counted across all accounts, deliberately: the history table does not
     * distinguish, and staying conservative is better than getting containers
     * rejected by Meta.
     */
    private suspend fun remainingPostBudget(userLimit: Int, now: Instant): Int {
        val cap = min(userLimit, AppConstants.INSTAGRAM_DAILY_PUBLISH_LIMIT)
        val used = history.countPublishedSince(now.minus(Duration.ofHours(24)))
        return (cap - used).coerceAtLeast(0)
    }

    private fun QueuePassSummary.merge(other: QueuePassSummary) = QueuePassSummary(
        accountsProcessed = accountsProcessed + other.accountsProcessed,
        considered = considered + other.considered,
        generated = generated + other.generated,
        published = published + other.published,
        awaitingApproval = awaitingApproval + other.awaitingApproval,
        failed = failed + other.failed,
        shouldRetry = shouldRetry || other.shouldRetry,
        skipReasons = skipReasons + other.skipReasons,
    )

    private companion object {
        const val TAG = "ProcessQueue"
        val SocialAccountRenewalWindow: Duration = Duration.ofDays(7)
    }
}

/** Transient errors are worth another pass; the rest will fail identically. */
private fun AppError.isTransient(): Boolean =
    this is AppError.Network || this is AppError.RateLimited
